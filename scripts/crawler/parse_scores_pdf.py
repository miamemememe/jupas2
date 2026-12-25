"""
Step 2: 批量解析 data/pdfs/ 目錄下各大學官方 Admission Scores PDF，
直接以表格抽取 upperQuartile / median / lowerQuartile / average，避免 LLM 猜測數字。
"""
import json
import re
from pathlib import Path
from typing import Dict

import pdfplumber
from config import DATA_DIR, PDF_DIR

CODE_RE = re.compile(r"\b(JS[0-9]{4}|JSS[A-Z][0-9]{2})\b")
NUM_RE = re.compile(r"^\d+(?:\.\d+)?$")


def parse_number(cell: str | None) -> float | None:
    if not cell:
        return None
    s = str(cell).strip().replace(",", "")
    return float(s) if NUM_RE.match(s) else None


def extract_scores_from_pdf(pdf_path: Path) -> Dict[str, dict]:
    found: Dict[str, dict] = {}
    with pdfplumber.open(pdf_path) as pdf:
        for page in pdf.pages:
            tables = page.extract_tables() or []
            for table in tables:
                if not table:
                    continue
                header_text = " ".join(str(c or "") for c in table[0]).lower()
                has_avg = "mean" in header_text or "average" in header_text or "平均" in header_text
                for row in table:
                    row_str = " ".join(str(c or "") for c in row)
                    m = CODE_RE.search(row_str.upper())
                    if not m:
                        continue
                    code = m.group(1).upper()
                    nums = [parse_number(c) for c in row]
                    valid_nums = [n for n in nums if n is not None and 5.0 <= n <= 600.0]
                    if not valid_nums:
                        continue
                    rec = {"upperQuartile": 0.0, "median": 0.0, "lowerQuartile": 0.0, "average": 0.0, "sourcePdf": pdf_path.name}
                    if len(valid_nums) >= 3 and not has_avg:
                        # 常見 UQ / Median / LQ 三欄
                        ordered = sorted(valid_nums[:3], reverse=True)
                        rec["upperQuartile"], rec["median"], rec["lowerQuartile"] = ordered
                    elif len(valid_nums) == 2:
                        ordered = sorted(valid_nums, reverse=True)
                        rec["median"], rec["lowerQuartile"] = ordered
                    else:
                        if has_avg:
                            rec["average"] = valid_nums[-1]
                        else:
                            rec["median"] = valid_nums[-1]
                    found[code] = rec
    return found


def main():
    pdf_files = sorted(PDF_DIR.glob("*.pdf"))
    merged: Dict[str, dict] = {}
    if not pdf_files:
        print(f"[INFO] {PDF_DIR} 目前沒有 PDF 檔案，跳過 PDF 解析（可隨時放入官方收分 PDF 後重跑此步）。")
    for pdf in pdf_files:
        print(f"[INFO] 解析 PDF: {pdf.name}")
        res = extract_scores_from_pdf(pdf)
        print(f"       抽取出 {len(res)} 門課程收分")
        merged.update(res)

    out_path = DATA_DIR / "pdf_scores.json"
    out_path.write_text(json.dumps(merged, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"[OK] 共整理 {len(merged)} 門課程收分至 {out_path}")


if __name__ == "__main__":
    main()
