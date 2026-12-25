#!/usr/bin/env python3
"""
Aggregates Master1 survey responses CSV into per-programme multi-attribute profiles
for MySQL table `jupas_programme_profiles` and JSON API upsert.
"""
import csv, json, sys
from collections import defaultdict

# Exact column index ranges (0-based) for Master1 249-column survey CSV
DIM_GROUPS = {
    "interestField": {
        73: "動物", 74: "電腦科技", 75: "財經金融", 76: "語言", 77: "領袖", 78: "數學",
        79: "邏輯", 80: "音樂", 81: "科學", 82: "大自然", 83: "政治", 84: "閱讀",
        85: "社交", 86: "繪畫創作", 87: "自我認知", 88: "教育別人", 89: "義工", 90: "文字創作",
    },
    "interestSubject": {
        101: "文科", 102: "電腦科學", 103: "經濟與商業", 104: "教育", 105: "工程技術",
        106: "法律", 107: "醫藥", 108: "自然科學", 109: "理科", 110: "社會學科",
    },
    "uniMotivation": {
        111: "師資及課程質素", 112: "大學環境", 113: "大學品牌", 114: "社會價值",
        115: "高收入", 116: "職業前景", 117: "學業繁忙度", 118: "社會地位",
    },
    "uniLife": {
        119: "專注學業", 120: "宿舍供應", 121: "國際生交流", 122: "內地生交流",
        123: "社團組織", 124: "兼職時間", 125: "社交生活", 126: "領袖能力",
        127: "品格道德", 128: "本地生比率", 129: "內地生比率",
    },
    "deptFeature": {
        130: "團隊項目", 131: "個人習作", 132: "考試評核", 133: "功課評核",
        134: "交流機會", 135: "碩士機會", 136: "背誦比重", 137: "分析理論",
        138: "綜合整合", 139: "批判評論", 140: "應用概念", 141: "領袖課程", 142: "品格課程",
    },
    "workScope": {
        143: "社會價值", 144: "幫助老人", 145: "幫助環境", 146: "幫助動物", 147: "幫助小孩",
        148: "幫助病人", 149: "處理文件", 150: "處理數字", 151: "處理方程式", 152: "對客人",
        153: "售賣產品", 154: "售賣服務", 155: "與小孩有關", 156: "與動物有關", 157: "服務別人",
        158: "與血液有關", 159: "與屍體有關",
    },
    "workValues": {
        160: "獲得權力", 161: "邏輯思考", 162: "容許鮮明性格", 163: "成就與能力掛鈎",
        164: "換位思考", 165: "單調環境", 166: "可表達不公", 167: "工作快樂", 168: "辦公室政治",
    },
    "workField": {
        169: "動物", 170: "電腦科技", 171: "財經金融", 172: "語言", 173: "領袖", 174: "數學",
        175: "邏輯", 176: "音樂", 177: "科學", 178: "大自然", 179: "政治", 180: "閱讀",
        181: "社交", 182: "繪畫創作", 183: "自我認知", 184: "教育別人", 185: "義工", 186: "文字創作",
    },
    "workSubject": {
        187: "人文學科", 188: "電腦科學", 189: "經濟與商業", 190: "教育", 191: "工程技術",
        192: "法律", 193: "醫藥", 194: "自然科學", 195: "理科", 196: "社會學科",
    },
    "workFeature": {
        197: "專業資格", 198: "外地公幹", 199: "外地發展", 200: "需要創意",
        201: "強紀律性", 202: "中期考證", 203: "短期進修", 204: "既定穿著",
    },
}

def aggregate_csv(csv_path):
    buckets = defaultdict(lambda: defaultdict(lambda: defaultdict(list)))
    sample_counts = defaultdict(int)
    grad_counts = defaultdict(int)

    with open(csv_path, "r", encoding="utf-8-sig", errors="replace") as f:
        rows = list(csv.reader(f))

    for row in rows[1:]:
        if len(row) <= 8:
            continue
        code = row[8].strip().upper()
        if not code.startswith("JS"):
            continue
        sample_counts[code] += 1
        has_grad = any(i < len(row) and row[i].strip() != "" for i in range(143, 205))
        if has_grad:
            grad_counts[code] += 1
        for dim, col_map in DIM_GROUPS.items():
            for idx, label in col_map.items():
                if idx < len(row):
                    raw = row[idx].strip()
                    if raw:
                        try:
                            val = float(raw)
                            if 0.0 <= val <= 10.0:
                                buckets[code][dim][label].append(val)
                        except ValueError:
                            pass

    profiles = []
    for code in sorted(sample_counts.keys()):
        attrs = {}
        for dim, label_map in buckets[code].items():
            dim_avg = {lbl: round(sum(vs) / len(vs), 2) for lbl, vs in label_map.items() if vs}
            if dim_avg:
                attrs[dim] = dim_avg
        profiles.append({
            "jupasCode": code,
            "sampleSize": sample_counts[code],
            "graduateSampleSize": grad_counts[code],
            "attributes": attrs,
        })
    return profiles

def write_sql(profiles, sql_path):
    lines = [
        "-- Auto-generated from Master1 survey CSV",
        "SET NAMES utf8mb4;",
        "USE rightpick_jupas;",
        "",
    ]
    for p in profiles:
        js = json.dumps(p["attributes"], ensure_ascii=True).replace("\\", "\\\\").replace("'", "''")
        lines.append(
            f"INSERT INTO jupas_programme_profiles (jupas_code, sample_size, graduate_sample_size, attributes_json) "
            f"VALUES ('{p['jupasCode']}', {p['sampleSize']}, {p['graduateSampleSize']}, '{js}') "
            f"ON DUPLICATE KEY UPDATE sample_size=VALUES(sample_size), "
            f"graduate_sample_size=VALUES(graduate_sample_size), attributes_json=VALUES(attributes_json);"
        )
    with open(sql_path, "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")

if __name__ == "__main__":
    if len(sys.argv) < 3:
        print("Usage: python3 build_programme_profiles.py <input.csv> <output.sql> [output.json]")
        sys.exit(1)
    profiles = aggregate_csv(sys.argv[1])
    write_sql(profiles, sys.argv[2])
    if len(sys.argv) >= 4:
        with open(sys.argv[3], "w", encoding="utf-8") as f:
            json.dump(profiles, f, ensure_ascii=False, indent=2)
    print(f"Aggregated {len(profiles)} programme profiles -> {sys.argv[2]}")
