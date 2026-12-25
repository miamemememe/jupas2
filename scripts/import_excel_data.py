"""
将 Google Sheet 导出的 RP-Formula.xlsx 转为 UTF-8 MySQL 导入脚本。
自动读取三个工作表：
  - jupas_calculation_methods_2026
  - jupas_programmes_2026
  - jupas_weight_2026

用法：
  pip install openpyxl
  python scripts/import_excel_data.py RP-Formula.xlsx sql/03_programmes.sql
"""
import sys
from pathlib import Path
import openpyxl


def sql_val(v):
    if v is None or str(v).strip() == "":
        return "NULL"
    if isinstance(v, (int, float)):
        return str(v)
    s = str(v).replace("\\", "\\\\").replace("'", "''")
    return f"'{s}'"


def main():
    if len(sys.argv) < 3:
        print("Usage: python import_excel_data.py <RP-Formula.xlsx> <output.sql>")
        sys.exit(1)

    xlsx_path = Path(sys.argv[1])
    out_path = Path(sys.argv[2])
    wb = openpyxl.load_workbook(xlsx_path, data_only=True)

    lines = ["USE rightpick_jupas;", "SET NAMES utf8mb4;", "SET FOREIGN_KEY_CHECKS=0;"]

    # 1. jupas_calculation_methods_2026
    if "jupas_calculation_methods_2026" in wb.sheetnames:
        ws = wb["jupas_calculation_methods_2026"]
        headers = [c.value for c in next(ws.iter_rows(min_row=1, max_row=1))]
        for row in ws.iter_rows(min_row=2, values_only=True):
            if not row or row[0] is None:
                continue
            mid, name = row[0], row[1]
            lines.append(
                f"INSERT INTO jupas_calculation_methods (calculation_method_id, name) "
                f"VALUES ({sql_val(mid)}, {sql_val(name)}) "
                f"ON DUPLICATE KEY UPDATE name = VALUES(name);"
            )

    # 2. jupas_programmes_2026
    if "jupas_programmes_2026" in wb.sheetnames:
        ws = wb["jupas_programmes_2026"]
        headers = [str(c.value).strip() if c.value else "" for c in next(ws.iter_rows(min_row=1, max_row=1))]
        idx = {h: i for i, h in enumerate(headers)}
        def get(r, key):
            i = idx.get(key)
            return r[i] if i is not None and i < len(r) else None

        for r in ws.iter_rows(min_row=2, values_only=True):
            pid = get(r, "programmeId")
            code = get(r, "jupasCode")
            if pid is None or not code:
                continue
            lines.append(
                "INSERT INTO jupas_programmes ("
                "programme_id, category_id, institution, jupas_code, name_en, name_zh, "
                "calculation_method_id, upper_quartile, median, lower_quartile, average_score, "
                "remark_en, remark_zh, personality_w, personality_s, personality_c, personality_i, personality_r, personality_e"
                ") VALUES ("
                f"{sql_val(pid)}, {sql_val(get(r, 'categoryId'))}, {sql_val(get(r, 'institution'))}, "
                f"{sql_val(code)}, {sql_val(get(r, 'nameEn'))}, {sql_val(get(r, 'nameZh'))}, "
                f"{sql_val(get(r, 'calculationMethodId'))}, {sql_val(get(r, 'upperQuartile'))}, "
                f"{sql_val(get(r, 'median'))}, {sql_val(get(r, 'lowerQuartile'))}, {sql_val(get(r, 'average'))}, "
                f"{sql_val(get(r, 'remarkEn'))}, {sql_val(get(r, 'remarkZh'))}, "
                f"{sql_val(get(r, '性格測試_W'))}, {sql_val(get(r, '性格測試_S'))}, {sql_val(get(r, '性格測試_C'))}, "
                f"{sql_val(get(r, '性格測試_I'))}, {sql_val(get(r, '性格測試_R'))}, {sql_val(get(r, '性格測試_E'))}"
                ") ON DUPLICATE KEY UPDATE name_zh = VALUES(name_zh), median = VALUES(median), lower_quartile = VALUES(lower_quartile);"
            )

    # 3. jupas_weight_2026
    if "jupas_weight_2026" in wb.sheetnames:
        ws = wb["jupas_weight_2026"]
        headers = [str(c.value).strip() if c.value else "" for c in next(ws.iter_rows(min_row=1, max_row=1))]
        idx = {h: i for i, h in enumerate(headers)}
        col_map = [
            ("CHI", "chi"), ("ENG", "eng"), ("MATH_CP", "math_cp"), ("LS", "ls_csd"),
            ("MATH_M1", "math_m1"), ("MATH_M2", "math_m2"), ("CLIT", "clit"), ("LITENG", "liteng"),
            ("CHIST", "chist"), ("ECON", "econ"), ("ERS", "ers"), ("GEOG", "geog"),
            ("HIST", "hist"), ("THS", "ths"), ("BIO", "bio"), ("CHEM", "chem"), ("PHY", "phy"),
        ]
        for r in ws.iter_rows(min_row=2, values_only=True):
            i_code = idx.get("jupasCode")
            if i_code is None or i_code >= len(r) or not r[i_code]:
                continue
            code = r[i_code]
            cols = ["jupas_code"] + [db_c for _, db_c in col_map]
            vals = [sql_val(code)] + [sql_val(r[idx[xl_c]] if xl_c in idx and idx[xl_c] < len(r) else 1.0) for xl_c, _ in col_map]
            updates = ", ".join(f"{db_c} = VALUES({db_c})" for _, db_c in col_map)
            lines.append(
                f"INSERT INTO jupas_weights ({', '.join(cols)}) VALUES ({', '.join(vals)}) "
                f"ON DUPLICATE KEY UPDATE {updates};"
            )

    lines.append("SET FOREIGN_KEY_CHECKS=1;")
    out_path.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"Generated {out_path} ({len(lines)} statements)")


if __name__ == "__main__":
    main()
