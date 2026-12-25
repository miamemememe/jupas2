import os
from pathlib import Path
from dotenv import load_dotenv

load_dotenv()

BASE_DIR = Path(__file__).resolve().parent
DATA_DIR = BASE_DIR / "data"
PDF_DIR = DATA_DIR / "pdfs"
OUTPUT_DIR = BASE_DIR / "output"

for d in (DATA_DIR, PDF_DIR, OUTPUT_DIR):
    d.mkdir(parents=True, exist_ok=True)

LLM_BASE_URL = os.getenv("LLM_BASE_URL", "https://apihub.agnes-ai.com/v1")
LLM_API_KEY = os.getenv("LLM_API_KEY", "sk-6ESdrpOlA90MtHm596savZPyy0AEl9l4JYbbxEaAeY4WiY")
LLM_MODEL_NAME = os.getenv("LLM_MODEL_NAME", "agnes-2.5-flash")

RIGHTPICK_API_BASE = os.getenv("RIGHTPICK_API_BASE", "http://localhost:8080/v1")
RIGHTPICK_API_KEY = os.getenv("RIGHTPICK_API_KEY", "")

# JUPAS 官方網站院校路徑 → RightPick 院校代碼與 categoryId 映射
INSTITUTION_SLUGS = {
    "cityu":  ("CityU", 1),
    "hkbu":   ("HKBU",  2),
    "ln":     ("LU",    3),
    "cuhk":   ("CUHK",  4),
    "eduhk":  ("EdUHK", 5),
    "polyu":  ("PolyU", 6),
    "hkust":  ("HKUST", 7),
    "hku":    ("HKU",   8),
    "hkmu":   ("HKMU",  9),
    "sssdp":  ("SSSDP", 10),
}

# 各校官方 DSE 換算分（用於自動校驗 median <= 全5**滿分）
SCALE_85 = {"5**": 8.5, "5*": 7.0, "5": 5.5, "4": 4.0, "3": 3.0, "2": 2.0, "1": 1.0, "U": 0.0}
SCALE_70 = {"5**": 7.0, "5*": 6.0, "5": 5.0, "4": 4.0, "3": 3.0, "2": 2.0, "1": 1.0, "U": 0.0}

INSTITUTION_SCALE = {
    "HKU":   SCALE_85,
    "CUHK":  SCALE_85,
    "HKUST": SCALE_85,
    "PolyU": SCALE_85,
    "CityU": SCALE_85,
    "HKBU":  SCALE_70,
    "LU":    SCALE_70,
    "EdUHK": SCALE_70,
    "HKMU":  SCALE_70,
    "SSSDP": SCALE_70,
}

# 現有 41 種計分方法 ID 對照表（與 JupasRuleEngineService.java 完全一致）
CALCULATION_METHODS = {
    1:  "Best 5",
    2:  "Best 6",
    3:  "Best 4",
    4:  "Best 5 只計甲類",
    5:  "Best 5 數學與M1/M2只計一科",
    6:  "3C+2X",
    7:  "E+Best4",
    8:  "E+Best5",
    9:  "E+M+Best3",
    10: "E+M+Best3 + HKUST第6科%",
    11: "E+M+Best3 + 0.2×6th",
    12: "E+M+Best4 + 0.2×7th",
    13: "E+M+M1/M2+Best2",
    14: "E+M+M1/M2+Best3 + 0.2×7th",
    15: "E+M+X+2S + HKUST第6科%",
    16: "E+M+X+2S 最多2科加權 + HKUST第6科%",
    17: "E+M+2X(S)+1S",
    18: "E+M+2X(S)+1S + HKUST第6科%",
    19: "E+M+Sci+Best2",
    20: "E+M/M1/M2+Sci+Best3",
    21: "E+M+Best3 或 E+M+指定科+Best2 + HKUST第6科%",
    22: "C+E+Best3",
    23: "C+E+Best3 + PolyU第6科10%",
    24: "C+E+M+Best2",
    25: "C+Best4",
    26: "M+Best4",
    27: "M+M1/M2+Best3",
    28: "C+E+M+Bio/Chem+Best2 不計M1/M2",
    29: "C+E+M+Bio/Chem+Best1",
    30: "Bio/Chem+Best4",
    31: "Best 5 + PolyU第6科10%",
    32: "Best 5 + 0.5×6th",
    33: "E+C+Best3 + HKUST第6科%",
    34: "E+M+Best4",
    35: "E+M+4S",
    36: "E+M+X(S)+3S",
    37: "E+Best3",
    38: "4C+2X",
    39: "E+4Science",
    40: "C+E+3Science",
    41: "Bio/Chem+Best5",
}

STANDARD_SUBJECT_COLS = [
    "CHI", "ENG", "MATH_CP", "MATH_M1", "MATH_M2",
    "BIO", "CHEM", "PHY", "ECON", "BAFS", "ICT", "GEOG", "HIST", "CHIST"
]
