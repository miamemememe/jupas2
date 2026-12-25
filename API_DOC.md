## 核心算分与推荐接口

| 功能模块 | 方法与路径 | 说明 |
| :--- | :--- | :--- |
| **健康检查** | `GET /v1/health` | 返回数据库连通性、课程/权重总数与 AI 配置状态 |
| **基础元数据** | `GET /v1/jupas/meta` | 返回科目列表、院校列表、37 种计分法字典与 11 维偏好配置 |
| **课程列表检索** | `GET /v1/jupas/programmes` | 支持按院校、关键词、计分法分页检索课程 |
| **单课详情** | `GET /v1/jupas/programmes/{jupasCode}` | 返回课程收生数据、最低门槛与各科加权明细 |
| **20 大意向落差分析** | `POST /v1/jupas/gap-analysis` | 上限 20 门意向课程；返回 `gapStatus`、`gapLabel`、`formulaBreakdown` 及可选 AI 建议 |
| **±1 分动态模拟** | `POST /v1/jupas/simulate` | 对比微调前后全库重算结果，返回新增合资格数量、跃升稳阵数量与连锁反应摘要 |
| **11 维动态佔重预览** | `POST /v1/jupas/weights-preview` | 根据工作/升学优先级排序实时计算 11 维权重分配 |
| **Top 20 推荐与算式透视** | `POST /v1/jupas/top20` | 结合 6 型人格、专业属性画像、11 维动态佔重与 DSE 成绩输出 Top 20 及逐步算式（支持 `sortMode`：`best_fit` / `personality` / `attribute` / `selectivity`） |
| **全合资格学科目录** | `POST /v1/jupas/eligible` | 全库横向扫描并过滤不合资格或严重低于收分线的课程，支持按院校、学科范畴与排序方式筛选 |
| **AI 追分建议与多轮对话** | `POST /v1/jupas/ai-chat` | 基于确定性算分结果生成单科追分建议与多轮问答 |
| **问卷提交** | `POST /v1/jupas/questionnaire`（别名 `/v1/jupas/submit`） | 提交用户问卷并入库 |

## 用户认证与多组合保存接口

| 方法与路径 | 权限 | 说明 |
| :--- | :--- | :--- |
| `POST /v1/auth/register` | 公开 | 注册普通账号（`USER`），返回会话令牌与用户信息 |
| `POST /v1/auth/login` | 公开 | 支持用户名或邮箱登录，返回 `Bearer Token` 与用户角色 |
| `POST /v1/auth/logout` | `USER` / `ADMIN` | 注销当前会话令牌 |
| `GET /v1/auth/me` | `USER` / `ADMIN` | 获取当前登录用户基础信息 |
| `GET /v1/user/profiles` | `USER` / `ADMIN` | 获取当前用户全部已保存的成绩/偏好组合（按最近使用倒序） |
| `POST /v1/user/profiles` | `USER` / `ADMIN` | 保存或更新命名组合，并设为默认最近使用组合 |
| `POST /v1/user/profiles/{id}/activate` | `USER` / `ADMIN` | 切换指定组合为当前默认组合 |
| `DELETE /v1/user/profiles/{id}` | `USER` / `ADMIN` | 删除指定保存组合 |

## 管理员后台接口（`ADMIN`）

| 方法与路径 | 说明 |
| :--- | :--- |
| `GET /v1/admin/programmes` | 查询结构化课程配置（最低要求、计分公式 `1..37` 与科目比重），支持关键词与院校筛选 |
| `PUT /v1/admin/programmes/{jupasCode}` | 保存或更新单门课程的收生要求、计分公式与科目比重（事务性同步 `jupas_programmes` 与 `jupas_weights`） |
| `POST /v1/admin/programmes/bulk-upsert` | 批量导入或更新课程配置（供前端 CSV/JSON 一键导入调用） |
| `POST /v1/admin/drafts` | 提报年度 JUPAS 变更草稿 |
| `GET /v1/admin/drafts` | 按状态（`DRAFT` / `APPROVED` / `REJECTED`）查询变更草稿 |
| `POST /v1/admin/drafts/{draftId}/review` | 审批草稿；`APPROVE` 时事务性回写 `jupas_programmes` 及可选的 `jupas_weights` |
| `POST /v1/admin/profiles/upsert` | 批量导入或更新专业属性画像 JSON |
| `GET /v1/admin/profiles/{jupasCode}` | 查询单门课程的专业属性画像 |
| `GET /v1/jupas/questionnaire` | 查询脱敏后的问卷记录 |

## 四、常见错误码

| HTTP 状态码 | `code` | 含义 |
| :--- | :--- | :--- |
| `400` | `INVALID_PARAMETER` / `BAD_REQUEST` | 请求参数校验失败或业务参数不合法 |
| `401` | `UNAUTHORIZED` | 缺少有效 `Bearer Token` 或 `X-API-Key`，或令牌已过期 |
| `403` | `FORBIDDEN` | 当前账号或密钥无权访问目标接口 |
| `404` | `NOT_FOUND` | 指定的课程、草稿或组合不存在 |
| `409` | `CONFLICT` | 状态冲突（如草稿已审批、用户名或邮箱已存在） |
| `429` | `RATE_LIMIT_EXCEEDED` | 触发接口分钟级限流 |
| `500` | `INTERNAL_ERROR` | 服务端内部异常 |
