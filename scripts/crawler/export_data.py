"""
Step 4: 合併抓取資料 + PDF 收分 + LLM 結構化結果，執行自動防呆校驗，
並匯出：
  1. output/jupas_missing_ready.xlsx（與 j.xlsx 同結構，可直接檢視或合併）
  2. output/insert_missing_programmes.sql（僅 INSERT IGNORE 新增缺失課程，絕不改動既有 182 門課）
  3. output/review_anomalies.xlsx（僅列出需要人工覆核的 5%–10% 異常課程）
  4. 可選 --push-drafts 直接推送至本機後端 POST /v1/admin/drafts
"""
import argparse
import json
from pathlib import Path
from typing import Dict, List

import httpx
import openpyxl

from config import (
    CALCULATION_METHODS,
    DATA_DIR,
    INSTITUTION_SCALE,
    OUTPUT_DIR,
    RIGHTPICK_API_BASE,
    RIGHTPICK_API_KEY,
    STANDARD_SUBJECT_COLS,
)


def load_jsonl_map(path: Path) -> Dict[str, dict]:
    out: Dict[str, dict] = {}
    if path.exists():
        with path.open("r", encoding="utf-8") as f:
            for line in f:
                if line.strip():
                    rec = json.loads(line)
                    out[rec["jupasCode"]] = rec
    return out


def estimate_max_score(inst: str, method_id: int, weights: dict) -> float:
    top_grade = INSTITUTION_SCALE.get(inst, {}).get("5**", 7.0)
    subject_count = 6 if method_id in (2, 8, 12, 14, 20, 28, 34, 35, 36, 38, 41) else 5
    if method_id in (3, 37):
        subject_count = 4
    w_vals = sorted([float(v) for v in weights.values() if isinstance(v, (int, float))], reverse=True)
    top_w = w_vals[:subject_count] if len(w_vals) >= subject_count else (w_vals + [1.0] * (subject_count - len(w_vals)))
    return round(sum(top_w) * top_grade, 2)


def validate_record(merged: dict) -> List[str]:
    issues = []
    mid = merged.get("calculationMethodId")
    if mid not in CALCULATION_METHODS:
        issues.append(f"非法 calculationMethodId={mid}")
    weights = merged.get("weights") or {}
    for k, v in weights.items():
        if not isinstance(v, (int, float)) or v < 0.5 or v > 10.0:
            issues.append(f"異常權重 {k}={v}")
    ref_score = merged.get("median") or merged.get("average") or 0.0
    max_sc = estimate_max_score(merged["institution"], mid or 1, weights)
    if ref_score > 0 and max_sc > 0 and ref_score > max_sc * 1.05:
        issues.append(f"收分({ref_score})高於推估滿分({max_sc})，請核對權重或計分法")
    if ref_score == 0:
        issues.append("尚未匹配到 PDF 收生分數（median/average 均為 0）")
    pers = merged.get("personality") or {}
    if sum(1 for v in pers.values() if v == 1) == 0:
        issues.append("六型人格全為 0")
    if (merged.get("confidence") or 1.0) < 0.75:
        issues.append(f"LLM 信心度偏低 ({merged.get('confidence')})")
    return issues


def sql_str(s: str | None) -> str:
    if s is None:
        return "NULL"
    return "'" + str(s).replace("\\", "\\\\").replace("'", "''") + "'"


def export_excel(rows: List[dict], path: Path, include_issues: bool = False):
    wb = openpyxl.Workbook()
    ws_p = wb.active
    ws_p.title = "jupas_programmes_2026"
    p_headers = [
        "programmeId", "categoryId", "institution", "jupasCode", "nameEn", "nameZh",
        "calculationMethodId", "upperQuartile", "median", "lowerQuartile", "average",
        "status", "remarkEn", "remarkZh",
        "性格測試_W", "性格測試_S", "性格測試_C", "性格測試_I", "性格測試_R", "性格測試_E",
    ]
    if include_issues:
        p_headers.append("reviewIssues")
    ws_p.append(p_headers)

    ws_w = wb.create_sheet("jupas_weight_2026")
    ws_w.append(["jupasCode"] + STANDARD_SUBJECT_COLS + ["extra_weights_json"])

    for idx, r in enumerate(rows, start=1001):
        pers = r.get("personality") or {}
        row_p = [
            idx, r["categoryId"], r["institution"], r["jupasCode"], r["nameEn"], r["nameZh"],
            r["calculationMethodId"], r["upperQuartile"], r["median"], r["lowerQuartile"], r["average"],
            "AUTO_2026", r["remarkEn"], r["remarkZh"],
            int(pers.get("W", 0)), int(pers.get("S", 0)), int(pers.get("C", 0)),
            int(pers.get("I", 0)), int(pers.get("R", 0)), int(pers.get("E", 0)),
        ]
        if include_issues:
            row_p.append("；".join(r.get("issues", [])))
        ws_p.append(row_p)

        w = r.get("weights") or {}
        extra = r.get("extraWeights") or {}
        ws_w.append(
            [r["jupasCode"]]
            + [float(w.get(col, 1.0)) for col in STANDARD_SUBJECT_COLS]
            + [json.dumps(extra, ensure_ascii=False) if extra else None]
        )
    wb.save(path)


def export_sql(rows: List[dict], path: Path):
    lines = [
        "-- RightPick JUPAS 缺失课程补全 SQL（仅 INSERT IGNORE，不覆盖已有课程）",
        "SET NAMES utf8mb4;",
        "",
    ]
    for idx, r in enumerate(rows, start=1001):
        pers = r.get("personality") or {}
        lines.append(
            "INSERT IGNORE INTO jupas_programmes "
            "(programme_id, category_id, institution, jupas_code, name_en, name_zh, calculation_method_id, "
            "upper_quartile, median, lower_quartile, average_score, remark_en, remark_zh, "
            "personality_w, personality_s, personality_c, personality_i, personality_r, personality_e) VALUES ("
            f"{idx}, {r['categoryId']}, {sql_str(r['institution'])}, {sql_str(r['jupasCode'])}, "
            f"{sql_str(r['nameEn'])}, {sql_str(r['nameZh'])}, {int(r['calculationMethodId'])}, "
            f"{r['upperQuartile']}, {r['median']}, {r['lowerQuartile']}, {r['average']}, "
            f"{sql_str(r['remarkEn'])}, {sql_str(r['remarkZh'])}, "
            f"{int(pers.get('W',0))}, {int(pers.get('S',0))}, {int(pers.get('C',0))}, "
            f"{int(pers.get('I',0))}, {int(pers.get('R',0))}, {int(pers.get('E',0))});"
        )
        w = r.get("weights") or {}
        extra = r.get("extraWeights") or {}
        extra_sql = sql_str(json.dumps(extra, ensure_ascii=False)) if extra else "NULL"
        lines.append(
            "INSERT IGNORE INTO jupas_weights "
            "(jupas_code, chi, eng, math_cp, math_m1, math_m2, bio, chem, phy, econ, bafs, ict, geog, hist, chist, extra_weights_json) VALUES ("
            f"{sql_str(r['jupasCode'])}, "
            + ", ".join(str(float(w.get(c, 1.0))) for c in STANDARD_SUBJECT_COLS)
            + f", {extra_sql});"
        )
    path.write_text("\n".join(lines), encoding="utf-8")


def push_to_admin_drafts(rows: List[dict]):
    headers = {"Content-Type": "application/json"}
    if RIGHTPICK_API_KEY:
        headers["X-API-Key"] = RIGHTPICK_API_KEY
    ok = 0
    with httpx.Client(timeout=15.0) as client:
        for r in rows:
            payload = {
                "jupasCode": r["jupasCode"],
                "institution": r["institution"],
                "sourceUrl": r.get("tcUrl", ""),
                "extractedJson": json.dumps(r, ensure_ascii=False),
            }
            resp = client.post(f"{RIGHTPICK_API_BASE}/admin/drafts", json=payload, headers=headers)
            if resp.status_code in (200, 201):
                ok += 1
    print(f"[OK] 已推送 {ok}/{len(rows)} 條草稿至 {RIGHTPICK_API_BASE}/admin/drafts")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--push-drafts", action="store_true", help="同時將結果推送到本機後端 /v1/admin/drafts")
    args = parser.parse_args()

    raw_map = load_jsonl_map(DATA_DIR / "raw_programmes.jsonl")
    llm_map = load_jsonl_map(DATA_DIR / "structured_programmes.jsonl")
    pdf_path = DATA_DIR / "pdf_scores.json"
    pdf_map = json.loads(pdf_path.read_text(encoding="utf-8")) if pdf_path.exists() else {}

    all_rows: List[dict] = []
    anomalies: List[dict] = []
    for code, raw in sorted(raw_map.items()):
        llm = llm_map.get(code, {})
        pdf = pdf_map.get(code, {})
        merged = {
            "jupasCode": code,
            "institution": raw["institution"],
            "categoryId": raw["categoryId"],
            "tcUrl": raw.get("tcUrl", ""),
            "nameZh": raw.get("nameZh") or code,
            "nameEn": raw.get("nameEn") or code,
            "calculationMethodId": llm.get("calculationMethodId", 1),
            "upperQuartile": pdf.get("upperQuartile", 0.0),
            "median": pdf.get("median", 0.0),
            "lowerQuartile": pdf.get("lowerQuartile", 0.0),
            "average": pdf.get("average", 0.0),
            "weights": llm.get("weights", {}),
            "extraWeights": llm.get("extraWeights", {}),
            "remarkZh": llm.get("remarkZh", ""),
            "remarkEn": llm.get("remarkEn", ""),
            "personality": llm.get("personality", {}),
            "confidence": llm.get("confidence", 0.0),
        }
        issues = validate_record(merged)
        merged["issues"] = issues
        all_rows.append(merged)
        if issues:
            anomalies.append(merged)

    export_excel(all_rows, OUTPUT_DIR / "jupas_missing_ready.xlsx", include_issues=False)
    export_excel(anomalies, OUTPUT_DIR / "review_anomalies.xlsx", include_issues=True)
    export_sql(all_rows, OUTPUT_DIR / "insert_missing_programmes.sql")

    print(f"[OK] 共處理 {len(all_rows)} 門缺失課程，其中 {len(all_rows) - len(anomalies)} 門一次通過自動校驗，{len(anomalies)} 門列入人工抽檢。")
    print(f"     - 匯入用 Excel : {OUTPUT_DIR / 'jupas_missing_ready.xlsx'}")
    print(f"     - 匯入用 SQL   : {OUTPUT_DIR / 'insert_missing_programmes.sql'}")
    print(f"     - 異常抽檢表   : {OUTPUT_DIR / 'review_anomalies.xlsx'}")

    if args.push_drafts and all_rows:
        push_to_admin_drafts(all_rows)


if __name__ == "__main__":
    main()
