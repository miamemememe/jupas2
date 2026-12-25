"""
Step 1: 從 JUPAS 官方網站抓取全港 12 間院校（8 大 + HKMU + SSSDP）課程目錄與詳情頁文字。
支援斷點續傳，並自動跳過 j.xlsx 中已存在的 182 門課程。
"""
import argparse
import asyncio
import json
import re
from pathlib import Path
from typing import Dict, Set, List

import httpx
import openpyxl
from bs4 import BeautifulSoup
from tqdm import tqdm

from config import DATA_DIR, INSTITUTION_SLUGS

HEADERS = {
    "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                  "(KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36",
    "Accept-Language": "zh-HK,zh;q=0.9,en;q=0.8",
}

CODE_PATTERN = re.compile(r"\b(JS[0-9]{4}|JSS[A-Z][0-9]{2})\b")


def load_existing_codes(xlsx_path: Path | None) -> Set[str]:
    if not xlsx_path or not xlsx_path.exists():
        return set()
    wb = openpyxl.load_workbook(xlsx_path, data_only=True)
    ws = wb["jupas_programmes_2026"] if "jupas_programmes_2026" in wb.sheetnames else wb.active
    headers = [c.value for c in ws[1]]
    code_col = headers.index("jupasCode") if "jupasCode" in headers else headers.index("jupas_code")
    codes = set()
    for r in ws.iter_rows(min_row=2, values_only=True):
        val = r[code_col]
        if val:
            codes.add(str(val).strip().upper())
    return codes


def load_done_codes(jsonl_path: Path) -> Set[str]:
    done = set()
    if jsonl_path.exists():
        with jsonl_path.open("r", encoding="utf-8") as f:
            for line in f:
                if line.strip():
                    done.add(json.loads(line)["jupasCode"])
    return done


async def fetch_text(client: httpx.AsyncClient, url: str, retries: int = 3) -> str:
    for attempt in range(retries):
        try:
            resp = await client.get(url, headers=HEADERS, timeout=20.0, follow_redirects=True)
            if resp.status_code == 200:
                return resp.text
        except Exception:
            pass
        await asyncio.sleep(1.0 * (attempt + 1))
    return ""


async def discover_programme_urls(client: httpx.AsyncClient) -> Dict[str, dict]:
    """從各院校列表頁發掘全部 JUPAS 代碼與詳情頁連結"""
    discovered: Dict[str, dict] = {}
    for slug, (inst_name, cat_id) in INSTITUTION_SLUGS.items():
        list_url = f"https://www.jupas.edu.hk/tc/programme/{slug}/"
        html = await fetch_text(client, list_url)
        if not html:
            print(f"[WARN] 無法讀取院校列表頁: {list_url}")
            continue
        soup = BeautifulSoup(html, "html.parser")
        for a in soup.find_all("a", href=True):
            href = a["href"]
            m = CODE_PATTERN.search(href.upper()) or CODE_PATTERN.search(a.get_text(" ", strip=True).upper())
            if not m:
                continue
            code = m.group(1).upper()
            full_tc = href if href.startswith("http") else f"https://www.jupas.edu.hk{href}"
            if "/en/" in full_tc:
                full_tc = full_tc.replace("/en/", "/tc/")
            full_en = full_tc.replace("/tc/", "/en/")
            if code not in discovered:
                discovered[code] = {
                    "jupasCode": code,
                    "institution": inst_name,
                    "categoryId": cat_id,
                    "tcUrl": full_tc,
                    "enUrl": full_en,
                }
    return discovered


def clean_html_to_text(html: str) -> tuple[str, str]:
    """提取頁面標題與主內容純文字"""
    if not html:
        return "", ""
    soup = BeautifulSoup(html, "html.parser")
    for tag in soup(["script", "style", "nav", "footer", "header"]):
        tag.decompose()
    h1 = soup.find("h1")
    title = h1.get_text(" ", strip=True) if h1 else ""
    main = soup.find("main") or soup.body or soup
    lines = [ln.strip() for ln in main.get_text("\n").splitlines() if ln.strip()]
    return title, "\n".join(lines)[:8000]


async def crawl_one(sem: asyncio.Semaphore, client: httpx.AsyncClient, meta: dict) -> dict:
    async with sem:
        tc_html = await fetch_text(client, meta["tcUrl"])
        en_html = await fetch_text(client, meta["enUrl"])
        title_zh, text_zh = clean_html_to_text(tc_html)
        title_en, text_en = clean_html_to_text(en_html)
        # 移除標題前綴代碼
        name_zh = re.sub(r"^JS[A-Z0-9]+\s*[-–:]?\s*", "", title_zh).strip()
        name_en = re.sub(r"^JS[A-Z0-9]+\s*[-–:]?\s*", "", title_en).strip()
        await asyncio.sleep(0.25)
        return {
            **meta,
            "nameZh": name_zh,
            "nameEn": name_en,
            "rawTextZh": text_zh,
            "rawTextEn": text_en,
        }


async def main_async(xlsx_path: Path | None, include_existing: bool, concurrency: int):
    existing = set() if include_existing else load_existing_codes(xlsx_path)
    out_path = DATA_DIR / "raw_programmes.jsonl"
    done = load_done_codes(out_path)

    async with httpx.AsyncClient() as client:
        discovered = await discover_programme_urls(client)
        print(f"[INFO] 官網共發掘 {len(discovered)} 門 JUPAS 課程；已有 {len(existing)} 門；已抓暫存 {len(done)} 門。")

        todo: List[dict] = [
            v for code, v in sorted(discovered.items())
            if code not in existing and code not in done
        ]
        print(f"[INFO] 本次待抓取 {len(todo)} 門缺失課程...")
        if not todo:
            return

        sem = asyncio.Semaphore(concurrency)
        tasks = [crawl_one(sem, client, item) for item in todo]
        with out_path.open("a", encoding="utf-8") as f:
            for coro in tqdm(asyncio.as_completed(tasks), total=len(tasks), desc="抓取 JUPAS 官網"):
                rec = await coro
                f.write(json.dumps(rec, ensure_ascii=False) + "\n")
                f.flush()
    print(f"[OK] 抓取完成，已儲存至 {out_path}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--xlsx", type=Path, default=None, help="現有 j.xlsx 路徑（用於自動跳過已存在的 182 門課）")
    parser.add_argument("--all", action="store_true", help="抓取全部課程，不跳過現有 182 門")
    parser.add_argument("--concurrency", type=int, default=6, help="並發請求數（預設 6）")
    args = parser.parse_args()
    asyncio.run(main_async(args.xlsx, args.all, args.concurrency))
