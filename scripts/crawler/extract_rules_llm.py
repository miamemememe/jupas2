"""
Step 3: 透過 Agnes API Hub（OpenAI 相容介面）批量將官方文字轉為結構化 JSON：
  - 映射至 37 種 calculationMethodId（1..37）
  - 抽出各科權重（含 extra_weights_json）
  - 依據現有課程 Few-Shot 範本自動推導六型人格標籤（W/S/C/I/R/E）
"""
import argparse
import json
from concurrent.futures import ThreadPoolExecutor, as_completed
from pathlib import Path
from typing import List, Set

import openpyxl
from openai import OpenAI
from tqdm import tqdm

from config import LLM_API_KEY, LLM_BASE_URL, LLM_MODEL_NAME, CALCULATION_METHODS, DATA_DIR

METHODS_TEXT = "\n".join(f"  {k}: {v}" for k, v in CALCULATION_METHODS.items())


def build_few_shot_examples(xlsx_path: Path | None, limit: int = 12) -> str:
    if not xlsx_path or not xlsx_path.exists():
        return ""
    wb = openpyxl.load_workbook(xlsx_path, data_only=True)
    ws = wb["jupas_programmes_2026"] if "jupas_programmes_2026" in wb.sheetnames else wb.active
    headers = [c.value for c in ws[1]]
    rows = [dict(zip(headers, r)) for r in ws.iter_rows(min_row=2, values_only=True)]
    samples = []
    step = max(1, len(rows) // limit)
    for r in rows[::step][:limit]:
        samples.append(
            f"- {r.get('jupasCode')} {r.get('nameZh')}: "
            f"W={r.get('性格測試_W',0)}, S={r.get('性格測試_S',0)}, C={r.get('性格測試_C',0)}, "
            f"I={r.get('性格測試_I',0)}, R={r.get('性格測試_R',0)}, E={r.get('性格測試_E',0)}"
        )
    return "\n".join(samples)


def load_done_codes(path: Path) -> Set[str]:
    done = set()
    if path.exists():
        with path.open("r", encoding="utf-8") as f:
            for line in f:
                if line.strip():
                    done.add(json.loads(line)["jupasCode"])
    return done


def build_prompt(rec: dict, few_shot: str) -> str:
    return f"""你是香港 JUPAS 升學數據結構化專家。請根據以下官方課程頁面文字，嚴格輸出 JSON（不要輸出 Markdown 標記或額外解釋）。

【課程基本資料】
- JUPAS 代碼: {rec['jupasCode']}
- 院校: {rec['institution']}
- 中文名: {rec.get('nameZh', '')}
- 英文名: {rec.get('nameEn', '')}

【可選的 37 種計分方法 calculationMethodId（1..37）】
{METHODS_TEXT}

【現有庫六型人格標註風格參考（0=否, 1=是）】
{few_shot}

【官方頁面原文（中文）】
{rec.get('rawTextZh', '')[:3500]}

【官方頁面原文（英文）】
{rec.get('rawTextEn', '')[:2500]}

請嚴格回傳以下 JSON 結構：
{{
  "jupasCode": "{rec['jupasCode']}",
  "calculationMethodId": 1,
  "weights": {{
    "CHI": 1.0, "ENG": 1.0, "MATH_CP": 1.0, "MATH_M1": 1.0, "MATH_M2": 1.0,
    "BIO": 1.0, "CHEM": 1.0, "PHY": 1.0, "ECON": 1.0, "BAFS": 1.0,
    "ICT": 1.0, "GEOG": 1.0, "HIST": 1.0, "CHIST": 1.0
  }},
  "extraWeights": {{}},
  "remarkZh": "簡潔中文計分與選科備註（不超過120字）",
  "remarkEn": "Concise English scoring & requirement remark",
  "personality": {{"W": 0, "S": 0, "C": 0, "I": 0, "R": 0, "E": 0}},
  "confidence": 0.9
}}
規則：
1. 若官方未提及某科加權，該科權重填 1.0；若 PolyU 使用 10/7 等大權重，按官方倍數填寫。
2. 非常規選修科（如 VA、MUSIC、DAT、HMSC、ERS、THS、PE、CLIT、LITENG）若有加權請放入 extraWeights。
3. personality 至少 1 項、最多 4 項為 1。
"""


def call_llm(client: OpenAI, rec: dict, few_shot: str) -> dict:
    prompt = build_prompt(rec, few_shot)
    resp = client.chat.completions.create(
        model=LLM_MODEL_NAME,
        temperature=0.1,
        response_format={"type": "json_object"},
        messages=[
            {"role": "system", "content": "你只輸出嚴格合法的 JSON 物件。"},
            {"role": "user", "content": prompt},
        ],
        timeout=45.0,
    )
    parsed = json.loads(resp.choices[0].message.content)
    parsed["jupasCode"] = rec["jupasCode"]
    return parsed


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--xlsx", type=Path, default=None, help="現有 j.xlsx 路徑（供六型人格 Few-shot 參考）")
    parser.add_argument("--workers", type=int, default=6, help="LLM 並發數（預設 6）")
    args = parser.parse_args()

    if not LLM_API_KEY:
        raise RuntimeError("請先在 .env 或環境變數設定 LLM_API_KEY")

    raw_path = DATA_DIR / "raw_programmes.jsonl"
    if not raw_path.exists():
        raise FileNotFoundError(f"找不到 {raw_path}，請先執行 crawl_jupas.py")

    out_path = DATA_DIR / "structured_programmes.jsonl"
    done = load_done_codes(out_path)
    few_shot = build_few_shot_examples(args.xlsx)

    records: List[dict] = []
    with raw_path.open("r", encoding="utf-8") as f:
        for line in f:
            if line.strip():
                r = json.loads(line)
                if r["jupasCode"] not in done:
                    records.append(r)

    print(f"[INFO] 待結構化 {len(records)} 門課程（已完成 {len(done)} 門）...")
    if not records:
        return

    client = OpenAI(api_key=LLM_API_KEY, base_url=LLM_BASE_URL)
    with ThreadPoolExecutor(max_workers=args.workers) as pool, out_path.open("a", encoding="utf-8") as fout:
        futs = {pool.submit(call_llm, client, r, few_shot): r["jupasCode"] for r in records}
        for fut in tqdm(as_completed(futs), total=len(futs), desc="LLM 批量結構化"):
            code = futs[fut]
            try:
                res = fut.result()
                fout.write(json.dumps(res, ensure_ascii=False) + "\n")
                fout.flush()
            except Exception as e:
                print(f"[ERR] {code} 解析失敗: {e}")
    print(f"[OK] 結構化結果已儲存至 {out_path}")


if __name__ == "__main__":
    main()
