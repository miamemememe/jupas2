"""一鍵依序執行 Step 1 → Step 2 → Step 3 → Step 4"""
import argparse
import subprocess
import sys
from pathlib import Path

BASE = Path(__file__).resolve().parent


def run(cmd):
    print("\n>>>", " ".join(str(x) for x in cmd))
    subprocess.check_call(cmd, cwd=BASE)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--xlsx", type=Path, required=True, help="現有 j.xlsx 完整路徑（自動跳過已存在的 182 門課）")
    parser.add_argument("--push-drafts", action="store_true", help="完成後自動推送到本機後端 /v1/admin/drafts")
    args = parser.parse_args()

    py = sys.executable
    run([py, "crawl_jupas.py", "--xlsx", str(args.xlsx)])
    run([py, "parse_scores_pdf.py"])
    run([py, "extract_rules_llm.py", "--xlsx", str(args.xlsx)])
    step4_cmd = [py, "export_data.py"]
    if args.push_drafts:
        step4_cmd.append("--push-drafts")
    run(step4_cmd)
