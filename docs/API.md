# REST API 约定（v0.1）

基础地址：`http://localhost:8080/api`

统一响应：`{ "code": 0, "message": "success", "data": {}, "timestamp": "..." }`。业务错误使用非零 `code`。除登录、刷新令牌、退出和 AI 配置状态外，接口统一使用 `Authorization: Bearer <JWT>`，服务端从令牌识别用户并隔离数据。

用户角色：`STUDENT`（学生，默认）、`REVIEWER`（学院审核）与 `ADMIN`（管理员），存于 `sys_user.role` 并写入 JWT 声明；登录响应返回 `refreshToken`（轮换式刷新令牌，服务端仅存 SHA-256 摘要）。

| 方法 | 路径 | 说明 | 状态 |
| --- | --- | --- | --- |
| POST | `/auth/login` | 学号密码登录，返回访问令牌与刷新令牌 | 已实现 |
| POST | `/auth/refresh` | 刷新令牌轮换：校验旧刷新令牌后撤销并签发新令牌对 | 已实现 |
| POST | `/auth/logout` | 退出登录：撤销刷新令牌，使其立即失效 | 已实现 |
| POST | `/files/upload` | 统一文件上传，字段 `file`；同用户上传相同内容（SHA-256 哈希一致）时直接复用已有附件记录，不重复落盘 | 已实现 |
| GET | `/files/{id}/preview` | 在线预览附件：以 `inline` 方式返回文件流（含正确 Content-Type），浏览器可直接展示图片/PDF/文本；鉴权同下载 | 已实现 |
| GET/POST | `/tasks` | 查询/创建待办 | 已实现 |
| PUT | `/tasks/{id}` | 编辑本人待办（标题、说明、优先级、状态、截止与提醒时间） | 已实现 |
| GET | `/reminders/upcoming` | 未来 24 小时内设置过提醒的待办与日程（只读查询；到点提醒由后端调度每分钟生成站内通知） | 已实现 |
| GET | `/calendar/events/upcoming` | 未来日程 | 已实现基础版 |
| POST | `/calendar/events` | 创建日程（支持 `remindMinutes` 提前提醒分钟数） | 已实现 |
| GET | `/ai/status` | AI 配置状态（免登录）：返回 `configured/provider/model`，不泄漏密钥；默认对接 DeepSeek | 已实现 |
| POST | `/ai/test` | 连通性测试（需登录）：发起一次最小对话，返回是否成功、耗时与模型回复摘要 | 已实现 |
| POST | `/ai/chat` | 智能问答（需登录）：先检索本人知识库与相关业务数据，再让模型**仅依据检索片段**作答并附来源；无片段时不调用模型、不编造 | 已实现 |
| GET | `/ai/tools` | 只读查询工具清单（待办/日程/信息/学业/知识库），需登录 | 已实现 |
| POST | `/ai/tools/{code}/invoke` | 执行只读查询：返回本人数据实时检索结果（统一行结构 `primary/secondary/tertiary`）并标注数据来源；不做模型生成、不编造内容 | 已实现 |
| GET/POST | `/courses` | 查询/创建当前用户课程 | 已实现 |
| PUT | `/courses/{id}` | 编辑课程 | 已实现 |
| GET/POST | `/courses/{id}/schedules` | 查询/创建课程上课安排 | 已实现 |
| GET/POST | `/experiments/projects` | 查询/创建实验项目 | 已实现 |
| GET | `/experiments/projects/{id}` | 实验项目、任务、依赖、成果与汇总统计 | 已实现 |
| PUT | `/experiments/projects/{id}` | 编辑实验项目名称、课程与说明 | 已实现 |
| DELETE | `/experiments/projects/{id}` | 删除项目及其任务、依赖、成果记录，并清理关联待办/日程 | 已实现 |
| POST | `/experiments/tasks` | 创建实验任务；确认的截止时间同步待办/日历 | 已实现 |
| PUT | `/experiments/tasks/{id}` | 编辑实验任务；计划或截止时间变化时重建待办/日历 | 已实现 |
| DELETE | `/experiments/tasks/{id}` | 删除任务及其依赖、成果记录与关联提醒 | 已实现 |
| PUT | `/experiments/tasks/{id}/status` | 更新任务状态 | 已实现 |
| POST | `/experiments/dependencies` | 创建实验任务依赖 | 已实现 |
| DELETE | `/experiments/dependencies/{id}` | 删除实验任务依赖 | 已实现 |
| POST | `/experiments/artifacts` | 将已上传附件登记为实验成果 | 已实现 |
| DELETE | `/experiments/artifacts/{id}` | 移除实验成果记录（保留原始文件） | 已实现 |
| GET | `/experiments/tasks/{id}/artifacts` | 查询实验成果（含附件名、大小与类型） | 已实现 |
| GET | `/files/{id}/download` | 下载附件；属主本人可访问，学院审核账号可下载学生的综测证明材料（业务类型 `ASSESSMENT`） | 已实现 |
| GET | `/timeline/week` | 按周聚合课程、实验课、实验计划与截止时间；课程项额外返回 `teacher/location/weeks` | 已实现 |
| GET | `/semesters` | 学期列表（学年、学期、开学日期、总周数） | 已实现 |
| GET | `/semesters/current` | 当前学期；前端据此计算第几周 | 已实现 |
| GET | `/imports/capabilities` | 查询 Excel/PDF/图片/OCR 能力状态 | 已实现 |
| POST | `/imports/analyze` | 上传并解析 Excel（课表/实验安排/成绩表）、PDF 或图片，生成待确认记录 | 已实现 |
| GET | `/imports/batches/{id}` | 查询导入批次与逐行识别结果 | 已实现 |
| POST | `/imports/candidates/{id}/confirm-schedule` | 编辑并确认一条课表/实验课记录；重复安排幂等 | 已实现 |
| POST | `/imports/candidates/{id}/confirm-grade` | 编辑并确认一条成绩记录，写入成绩单；只保存原始分数/绩点，不套用学校换算公式 | 已实现 |
| GET | `/information` | 信息收件箱分页；参数 `query/status/category/onlyUnread/page/size` | 已实现 |
| GET | `/information/stats` | 待处理、未读、今日新增、3 天内截止与未读通知数 | 已实现 |
| GET | `/information/{id}` | 信息详情；默认标记已读并同步已读通知 | 已实现 |
| POST | `/information` | 粘贴文本创建信息，规则/AI 抽取后进入待确认；规则抽取字段附原文片段证据 `evidence` | 已实现 |
| POST | `/information/upload` | 上传 PDF/图片/TXT/Markdown，字段 `file` | 已实现 |
| PUT | `/information/{id}` | 修正标题、分类、时间、地点、材料等字段 | 已实现 |
| PUT | `/information/{id}/status` | 处理状态：`PENDING/LATER/REGISTERED/DONE/ARCHIVED` | 已实现 |
| DELETE | `/information/{id}` | 逻辑删除本人信息 | 已实现 |
| POST | `/information/{id}/convert` | `target=TODO` 转待办，`target=CALENDAR` 加入日程 | 已实现 |
| POST/DELETE | `/information/{id}/tags`、`/tags/{name}` | 增加/移除标签 | 已实现 |
| GET/POST | `/information/sources` | 查询/新增公开网页来源 | 已实现 |
| PUT | `/information/sources/{id}/enabled` | 启用/停用来源 | 已实现 |
| POST | `/information/sources/{id}/fetch` | 立即抓取一次；距上次抓取不足 5 分钟拒绝；成功按来源间隔排期 `nextFetchAt`，失败按指数退避重试（30/60/120…分钟，上限 24 小时）并累计 `consecutiveFailures` | 已实现 |
| GET | `/notifications` | 通知列表，参数 `unreadOnly/limit` | 已实现 |
| GET/PUT | `/notifications/preferences` | 通知偏好查询与设置；`informationNew` 关闭后新信息不再生成站内通知 | 已实现 |
| GET | `/notifications/unread-count` | 未读通知数 | 已实现 |
| PUT | `/notifications/{id}/read` | 单条已读 | 已实现 |
| PUT | `/notifications/read-all` | 全部已读 | 已实现 |
| GET | `/academic/plans` | 已确认培养方案列表 | 已实现 |
| GET | `/academic/plans/{id}` | 培养方案、13 类学分要求与限选课程范围 | 已实现 |
| PUT | `/academic/plan` | 选择当前培养方案，参数 `planId` | 已实现 |
| GET | `/academic/overview` | 学分进度、双口径加权结果与多学期趋势 | 已实现 |
| GET/POST | `/academic/grades` | 查询/手工创建本人真实成绩 | 已实现 |
| PUT/DELETE | `/academic/grades/{id}` | 编辑/删除本人原始成绩记录 | 已实现 |
| GET | `/assessment/rules` | 规则版本、四类素养模板与计分口径，参数 `academicYear` | 已实现 |
| GET | `/assessment/overview` | 综合评价、四类素养进度、德育等级与全部记录 | 已实现 |
| GET/PUT | `/assessment/profile` | 学年档案：体测是否达标、德育扣分/互评/教师评议 | 已实现 |
| GET/POST | `/assessment/records` | 查询/创建本人综测记录 | 已实现 |
| PUT/DELETE | `/assessment/records/{id}` | 编辑/删除本人综测记录 | 已实现 |
| GET | `/assessment/records/{id}/history` | 提交/审核历史留痕（操作人、前后状态、意见、时间），本人与负责该学院的审核账号可查看 | 已实现 |
| POST | `/assessment/records/{id}/submit` | 提交单条本人综测记录进入学院审核 | 已实现 |
| POST | `/assessment/records/submit-all` | 批量提交当前学年本人可提交记录 | 已实现 |
| POST | `/assessment/records/{id}/review` | 学院审核：通过/退回，仅负责该学生学院的 REVIEWER 可操作 | 已实现 |
| GET | `/assessment/review/pending` | 学院审核台待审列表，仅返回负责学院学生的记录，含 `collegeId/collegeName/assigneeId/assigneeName` | 已实现 |
| GET | `/assessment/review/scope` | 当前审核账号负责的学院、是否已分配与提示文案 | 已实现 |
| GET | `/assessment/review/stats` | 待审统计：总数、已分配、未分配、协作审核员数与各学院分布 | 已实现 |
| GET | `/assessment/review/reviewers` | 可转交/分配的审核员（与当前账号至少共同负责一个学院） | 已实现 |
| POST | `/assessment/records/{id}/transfer` | 转交一条待审记录给同学院审核员，写分配日志 | 已实现 |
| POST | `/assessment/review/assign` | 批量分配待审记录给处理人，写分配日志 | 已实现 |
| GET | `/admin/colleges` | 学院字典，参数 `includeDisabled`；仅 ADMIN | 已实现 |
| POST | `/admin/colleges` | 新增学院（编码唯一，创建后不可改）；仅 ADMIN | 已实现 |
| PUT | `/admin/colleges/{id}` | 修改学院名称、启停与排序；仅 ADMIN | 已实现 |
| GET | `/admin/students` | 学生列表，参数 `keyword/collegeId`（`collegeId=-1` 表示未设置学院）；仅 ADMIN | 已实现 |
| PUT | `/admin/students/{id}/college` | 设置/清除学生学院；仅 ADMIN | 已实现 |
| GET | `/admin/reviewers` | 审核员及其负责学院；仅 ADMIN | 已实现 |
| GET/PUT | `/admin/users/{id}/colleges` | 查询/全量设置审核员负责学院；仅 ADMIN | 已实现 |
| POST | `/imports/candidates/{id}/confirm-college` | 确认学生名单候选的学院归属，写回学生账号；仅 ADMIN | 已实现 |

## 学业中心约定

- 成绩手工录入字段：`courseCode/courseName/semester/requirementId/credit/score/gradePoint/passed/includedInGpa/confirmed`。`passed` 为必填布尔值，系统不根据 60 分推断；`includedInGpa` 与 `confirmed` 默认 `true`。`score` 限定为 0–100 的百分制原始值，`gradePoint` 原样保存，不假设为 4 分制。
- 只有 `confirmed=true` 的培养方案可选择。课程代码精确命中当前方案限选范围时自动归入 `MAJOR_LIMITED`；其他课程必须手工选择类别，未归类课程不抵扣分类学分。切换方案时保留同名类别并重新匹配限选代码。
- 同课程按规范化课程代码去重，无代码时按 NFKC 规范化并去除空白后的课程名去重。以学期最晚、再按更新时间与 ID 最晚的已确认记录作为当前有效记录，不取最高分；这是系统确定性统计规则，不代表学校重修认定办法。
- 学分进度只统计有效记录中 `confirmed=true && passed=true` 的课程。类别 `earnedCredits` 可超过要求；总 `satisfiedCredits` 为各类 `min(earnedCredits, requiredCredits)` 之和，`earnedCredits` 则保留包含未归类及超出部分的原始累计。
- `weightedScore` 与 `weightedGradePoint` 分别以课程学分为权重，只使用已确认且 `includedInGpa=true` 的有效记录；某一值为空时，该课程不进入此项分子和分母。二者独立展示，不执行 4 分制换算，也不声称是学校官方 GPA。
- V4 种子数据来自《软件学院2024级各专业修读学分要求》和《软件学院2024级各专业限选课程修读范围（推免）》，覆盖 6 个专业/方向，每专业总要求 180 学分。

## 综测中心约定

- 学年统一使用 `2026-2027` 形式；规则版本写入 `assessment_rule_set`，规则值集中在后端 `AssessmentRuleCatalog`，不散落在 SQL。当前版本 `SDU-SC-ASSESS-2026-V1` 依据《山东大学软件学院本科生综合评价实施办法0927(1) (1).pdf》。
- 四类素养上限：身心 15（基础≤9+成果≤6）、文艺 15（基础≤9+成果≤6）、劳动 25（基础≤15+成果≤10）、创新 45（基础≤5+突破提升≤40）。素质能力为四项之和，满分为 100。
- 体育活动/美育活动基础分按院级/校级/省级/国家级 1/2/4/6；讲座类按学院执行口径（用户确认）院级 0.5、校级 1，其他级别文件未明确，系统暂不支持。体测不达标时身心基础分整体为 0。
- 身心、文艺成果不累计，取单次最高；劳动成果中社会工作荣誉同类取最高，实践/志愿团队第一队正常、第二队减半、第三队再减半且最多三队，宿舍文化节多项合计≤4，劳动成果合计≤10。
- 创新基础中竞赛按赛事等级系数 A+×2、A×1、A-×2/3、B×1/2、C×1/4、D×1/8、E×1/16 折算，同项目取最高奖、最多三项、团队依次减半；创新基础合计≤5。创新突破按科研成果、竞赛获奖、国际组织实习三个模块分别取最高，模块间可累加但总分≤40。
- 成果需学院审议或原文存在表述差异时，记录可带 `reviewScore`（学院认定分），后端校验不超过项目上限，并以认定分作为该记录最终分值；`manualScore=true` 的项目必须填写认定分。
- 德育=记实 70 分-扣分+同学互评（≤10）+教师评议（≤20），总分限定 0–100；≥90 优秀、≥80 良好、≥60 合格、<60 不合格。
- 综合评价成绩=学业水平（学业中心学分加权平均分）×90%+素质能力×10%；学业成绩未录入时总分为空，前端显示“待录入”，不猜测换算口径。
- 记录状态流转：`DRAFT`（草稿，不计入汇总）→ `PENDING`（已提交，待学院审核）→ `APPROVED`（学院通过）/ `REJECTED`（学院退回，必须填写意见，可修改后重新提交）；`CONFIRMED` 作为兼容的历史已确认状态。删除采用逻辑删除。
- 审核权限：`POST /assessment/records/{id}/review`、`GET /assessment/review/pending`（学院审核台）与审核历史仅限 `REVIEWER` 角色账号调用，且学生必须归属审核员负责的学院；未分配学院的审核员待审列表为空并在 `review/scope` 返回提示。学生账号调用返回业务错误；审核人默认取当前审核账号的显示名。审核员可经 `GET /files/{id}/download` 直接下载待审记录的证明材料。开发环境演示账号：学生 `2024000000`、学院审核 `8888000000`、管理员 `9999000000`（密码均为 `Sdu@2026`）。
- 审核留痕：每次提交与审核都会写入 `audit_record`（业务类型 `ASSESSMENT_RECORD`），记录操作人、前后状态、审核意见与时间；`GET /assessment/records/{id}/history` 返回按时间排序的历史，学生只能查看自己的记录，`REVIEWER` 只能查看负责学院学生的记录。

## 学院维度与审核分工约定

- 学院字典表 `college` 仅内置「软件学院」（编码 `SOFTWARE`）；其余学院暂不开放，由管理员按需新增。编码创建后不可修改，停用的学院不能再分配给学生或审核员。
- 学生学院存于 `sys_user.college_id`，可由管理员手工设置，或通过学生名单导入后逐条确认；未设置学院的学生在审核台标记「学院待补充」，不会被任何审核员看到。
- 审核员与学院为多对多（`sys_user_college`），一个审核员可负责多个学院；待审范围统一按「学生学院 ∈ 审核员负责学院」过滤，审核、历史、转交、批量分配复用同一校验。
- 分配与转交只改变任务处理人 `assessment_record.assignee_id`，不锁定审核权限；处理人必须负责该学生学院。每次分配/转交写入 `assessment_assignment_log`（来源、目标、操作人、备注）。
- 学生重新提交（含退回后重提）会清空处理人、审核人与审核意见，避免沿用上一轮分工。
- 学院管理接口（`/admin/**`）仅 `ADMIN` 可调用；学生名单导入同样仅限管理员，未知学院不会自动创建。

## 知识库约定

- 资料入口两类：`POST /knowledge/upload`（文件，PDF/TXT/MD 提取正文；图片需本机 OCR，未配置时如实标记 `FAILED` 入库，配置后可重建索引补全；docx/pptx/xlsx 等仅存档）与 `POST /knowledge/note`（文本笔记，后端生成 Markdown 文件存档后关联）。均复用统一文件服务，`attachment_id` 必填。
- `index_status` 如实反映提取结果：`INDEXED`（正文已建 ngram 全文索引）、`FAILED`（提取失败，如扫描件或 OCR 未配置，可 `POST /knowledge/documents/{id}/reindex` 重试）、`ARCHIVED_ONLY`（该类型不支持内容提取，仅按标题/关键词/摘要检索）。系统不生成虚假正文。
- 资料分享：`POST /knowledge/documents/{id}/share` 生成 8 位分享码（重复调用幂等），`DELETE` 撤销；`GET /knowledge/shared/{code}` 免登录只读返回标题、类型、摘要、关键词与要点片段（600 字），不含全文与附件。
- 检索：`GET /knowledge/documents?query=&courseId=&semester=&docType=&indexStatus=&page=&size=`，全文走 `MATCH ... AGAINST ... IN BOOLEAN MODE`（ngram 分词，支持中文），并以 `summary/project_name/keywords` 的 `LIKE` 兜底覆盖仅存档文档；有查询词时按相关度排序。
- 问答 `POST /knowledge/ask` 为检索式来源追溯：只返回知识库中真实命中的文档片段（附文档 ID 与附件下载），整句未命中时按分词降级重试，仍无结果则 `answered=false` 并如实提示；不接 AI 生成，绝不编造答案。
- 元数据（标题/课程/学期/项目名/关键词/摘要）通过 `PUT /knowledge/documents/{id}` 更新；关联课程会校验属主，并在未显式指定学期时自动继承课程的学期字段。关键词按中英文逗号/分号切分，去重后最多 10 个。
- 删除为逻辑删除，附件保留；下载走统一 `GET /files/{id}/download`（需登录态）。

## 信息中心约定

- 抽取分两层：配置 `AI_BASE_URL/AI_API_KEY` 时调用 OpenAI 兼容接口，否则使用规则抽取；两者都只生成建议字段。
- 所有 `deadlineAt` 默认 `deadlineConfirmed=0`，用户点击“确认截止时间”后才视为正式时间。
- 内容指纹按标题归一化后 SHA-256 计算，同一用户重复标题不会重复入库；重复抓取返回 `newCount=0`。
- 网页抓取仅支持公开列表页，编码优先取响应头，其次读取 HTML `meta charset`，最后回退来源配置（默认 `GB18030`）。微信公众号不提供稳定公开列表，需粘贴正文或上传截图。
- 搜索当前使用标题/摘要/正文/主办方 `LIKE`；中文全文索引需评估分词方案后再启用。

## 导入批次约定

- `analyze` 会写入 `detectedType`：`COURSE_SCHEDULE`（课程表）、`LAB_SCHEDULE`（实验安排表）、`ASSESSMENT`（综测记录表）、`GRADE`（成绩表）、`STUDENT_ROSTER`（学生名单）。
- 课程表/实验安排表/成绩表会生成可确认记录（`candidateType` 分别为 `COURSE_SCHEDULE`、`LAB_SCHEDULE`、`GRADE`）；成绩表只保留原始分数与原始绩点，是否通过由用户确认，不根据分数推断。综测记录表仍返回 `UNSUPPORTED_TYPE` 和 `errorMessage`，不写入任何候选记录，避免产生错误数据。
- 学生名单（表头含「学号」「姓名」，可选「学院」）仅管理员可导入，候选类型为 `STUDENT_ROSTER`，逐行状态为 `PENDING`（学院已匹配）、`NEEDS_COLLEGE`（学院未知需选择）、`STUDENT_NOT_FOUND`（学号无对应学生账号）或 `INVALID`；确认前不写库，未知学院不会自动创建。
- PDF 与图片生成 `TEXT` 候选，只保存识别文本，不自动写入课表。
- 表头识别支持两种课表：长表（每行一条安排）与网格表（表头星期一到星期日、左侧节次）。网格表会按单元格自动识别课程、教师、地点、周次，并在合并单元格处只生成一条候选；节次未标注具体时间时状态为 `NEEDS_REVIEW`，需在确认前补齐。

## 待扩展规范

- 分页统一使用 `page`、`size`，返回 `records/total/current/size`。
- 文件上传成功后写入 `file_attachment`，存储经 `FileStorage` 适配器（当前实现为本地磁盘 `LocalStorage`，按用户目录隔离）；同用户上传相同内容（SHA-256）时复用已有附件记录，不重复落盘。接入云对象存储时新增适配器实现即可。
- 所有智能提取结果默认进入待确认态；未配置 OCR 时图片记录进入 `NEEDS_OCR`，不生成虚假文本。
- 规则抽取字段（截止时间、活动开始、地点、面向对象、材料要求）随信息返回原文片段证据 `evidence`（字段名 → 片段），供用户核对抽取结果是否来自原文；AI 覆盖合并时证据仍取规则命中片段。
- 修改分数、提交审核、删除原始资料等重要操作必须有确认或审计记录。

