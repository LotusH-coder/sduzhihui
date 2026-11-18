# 架构说明

## 技术边界

- 前端使用 UniApp + Vue 3 + TypeScript + Pinia，H5 作为第一阶段演示端，结构可继续扩展到小程序/App。
- 后端采用模块化单体 Spring Boot。各业务模块独立目录，共用 `common`、`user`、`college`、`file`、`task`、`calendar` 基础能力。
- MySQL 负责业务事实和规则版本；文件第一阶段落本地目录，数据库保存附件元数据，接口为对象存储迁移预留边界。
- 数据库结构由 Flyway 版本化迁移管理（`backend/src/main/resources/db/migration`）：空库自动建表，已有库以 V1 为基线、只执行后续增量。
- 学期配置存放在 `semester` 表（学年、学期、开学日期、总周数），课表周次、成绩学期和综测学年统一从这里读取，不在页面写死。
- 文件识别由 `importer` 模块统一接入：Excel 使用 Apache POI，文本型 PDF 使用 PDFBox，图片 OCR 使用可配置的本机 Tesseract。导入先按表头识别表格类型（课程表/实验安排表/综测记录表/成绩表/学生名单），只对课表类生成可确认记录；识别结果先落入导入候选表，确认后才进入课程安排。学生名单仅管理员可导入，确认后只写学生学院；未知学院不会自动创建。
- 课表确认按“课程 + 星期 + 起止时间 + 周次 + 类型”幂等，同一份文件重复导入不会产生重复安排。
- `timeline` 查询把课程安排、实验课上机安排和日历事件聚合到同一周网格中；不同来源仍保留独立类型，避免把实验时间与实验截止时间混为一谈。
- `information` 模块负责信息收件箱：公开网页来源抓取或用户粘贴/上传 → 规则抽取（可选 AI 覆盖）→ 指纹去重 → 待确认字段 → 转待办/日程。抓取失败只记录到来源，不阻塞其他来源；通知与信息通过 `business_type/business_id` 关联。
- `academic` 模块将培养方案、分类要求、限选范围、用户方案选择与原始成绩分别建模。`AcademicCalculator` 是无数据库依赖的纯计算组件，统一完成有效成绩去重、分类学分封顶、双口径加权和学期趋势；控制器与服务只负责鉴权、归类和持久化，不在前端复制计算规则。
- `assessment` 模块把规则版本、学年档案（体测与德育）和综测记录分开建模；`AssessmentRuleCatalog` 保存四类素养的版本化规则，`AssessmentCalculator` 负责单条计分与封顶汇总。学业分只读取 `AcademicService` 的学分加权平均分，不由前端或 AI 推算。审核范围由 `college` 模块提供：学生学院 ∈ 审核员负责学院，审核、历史、转交与批量分配复用同一校验。
- `knowledge` 模块以 `knowledge_document` 为核心，复用统一文件服务（附件必关联）。正文提取按文件类型如实标记 `INDEXED/FAILED/ARCHIVED_ONLY`；全文检索使用 MySQL ngram 分词布尔模式并以元数据 `LIKE` 兜底；`ask` 只做检索式来源追溯，返回真实命中片段与附件出处，不接 AI 生成内容。

## 数据可信原则

培养方案、学分口径、GPA 规则和综测规则必须来源于学校/学院正式材料，经过用户确认后启用。附件原件永久关联，AI 不可自动确认截止时间、材料真实性或最终得分。

## 模块所有权

| 公共底座 | 业务模块 |
| --- | --- |
| user / college / file / task / calendar / common | information / ai / experiment / academic / assessment / knowledge |

详细成员边界见 `TEAM_TASKS.md`，表结构见 `backend/src/main/resources/db/migration`（Flyway 版本化迁移）。

