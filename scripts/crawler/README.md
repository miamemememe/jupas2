# RightPick JUPAS 课程数据采集与结构化流水线

本工具用于采集香港 JUPAS 院校课程页面与官方收分 PDF，通过 LLM 将入学要求与科目加权结构化为标准 JSON，校验后导出可直接导入 MySQL／Excel 的数据，或推送至后端草稿审核队列（`POST /v1/admin/drafts`）。

## 快速开始（Windows）

```powershell
# 1. 进入爬虫脚本目录
cd D:\GitHub\jupas\scripts\crawler

# 2. 安装依赖
pip install -r requirements.txt

# 3. 复制环境变量模板并按需配置 LLM_API_KEY
copy .env.example .env

# 4. （可选）将各大学官方 Admission Scores PDF 放入 data\pdfs\ 目录

# 5. 执行全流程（自动跳过基准 Excel 中已存在的课程）
python run_pipeline.py --xlsx "D:\GitHub\jupas\12-22.xlsx"
```

## 输出文件（位于 `output/` 目录）

1. `jupas_missing_ready.xlsx`：结构化课程表与科目权重表。
2. `insert_missing_programmes.sql`：使用 `INSERT IGNORE` 的 SQL 导入脚本，避免覆盖已有课程记录。
3. `review_anomalies.xlsx`：自动校验标记出的待人工复核异常记录。

## 断点续传与草稿推送

- `crawl_jupas.py` 与 `extract_rules_llm.py` 支持断点续传，中断后重跑会自动跳过已完成课程。
- 执行 `python export_data.py --push-drafts` 可将待审核变更推送至后端 `/v1/admin/drafts` 接口。
