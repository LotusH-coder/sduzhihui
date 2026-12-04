# 三人分工

> 山东大学软件学院 · 协同码力实践挑战赛 · 赛题 3：校园"信息碎片"聚合与稍后读工具

## 队长

### 负责的后端目录

| 包/Controller | 说明 |
|---|---|
| `ai/` 全部（Controller + DTO + Service） | AI ReAct 模块——AiChatClient 6 步循环、AiChatService 写意图路由 + buildTools 16 工具 schema、AiQueryService invoke/execute 实现 |
| `information/` 全部 | 赛题 3 核心——InformationService CRUD + ingest 自动标签 + Jaccard 去重、AiInformationExtractor 字段抽取 + extractTags 两层标签、InformationFetchService 定时/手动抓取、InformationExtractor 规则降级 |
| `common/` 全部 | GlobalExceptionHandler 全局异常、SecurityConfig + JwtFilter 鉴权拦截器、UserContext 自动注入、JacksonConfig、ApiResponse、BusinessException 等 |
| `experiment/` 全部 | ExperimentController / ExperimentService，项目+任务 CRUD，状态机（TODO/IN_PROGRESS/DONE/BLOCKED），任务依赖 + 成果附件 |
| `file/` 全部 | FileController，SHA-256 同用户去重、在线预览、FileStorage 存储适配器 |
| `knowledge/` 全部 | KnowledgeService + KnowledgeSnippets，PDF/TXT/MD 提取正文、ngram 中文全文检索、检索式问答、分享码 |
| `dashboard/DashboardController` | 工作台总览聚合 |
| `reminder/` 全部 | 到点提醒生成站内通知、24 小时内补推、同一提醒只推一次 |
| `semester/` + `user/` 全部 | 学期 CRUD、AuthController 登录/登出、AdminUserController 审核员/管理员接口 |
| `college/` 全部 | AdminCollegeController，学院字典、学生学院归属、审核员负责学院 |
| `importer/Imp*Service`（文件解析之外部分） | ImportService 主流程、候选→确认双写 |

### 数据库迁移（全部由队长提交）

Flyway V1 ~ V17：

- V1：init schema（17 张核心表 + 开发账号 bootstrap）
- V2~V5：字段/索引/枚举修正
- V6~V8：信息收件箱 tag + tag_link + notification
- V9~V11：任务状态机、提醒、审计字段
- V12：experiment_task 依赖表 + artifact 附件表
- V13：综测审核状态机 + 学院字典
- V14~V15：综测审核转交、批量分配、审核历史、学生学院归属、待审统计、管理员学院管理
- V16：experiment_project 默认值 + experiment_task 依赖校验
- V17：**演示数据**（学业 18 门 / 综测 16 条 / 实验 4 项目 11 任务 / 日程 5 条 / 待办 3 条）

### 主要交付物

- ReAct 架构：自研 6 步循环控制器 + 16 工具 schema，跑通真实执行链路（创建项目 / 创建任务 / 更新状态 均在 trace 里可见）
- 自动标签：两层策略（关键词 0 token 快速匹配 → AI 补充 2-5 个，merge+dedup 后截断 5 个）
- 相似度去重：fingerprint（title+url SHA256）+ 中文 2-gram / 英文词集合 Jaccard > 0.7
- 写意图路由正则：AiChatService.isWriteIntent() —— 命中写/创建/新建/录入/粘贴/抓取/加源/转 任一关键词进 ReAct，否则走 RAG 单轮省 token
- 安全鉴权体系：JWT + UserContext 自动注入 + 业务层状态机保护 + 双重鉴权不绕过
- README / docs 全部文档（项目结构、API、架构说明、AI 工具声明、许可证清单）
- 整体技术选型和架构决策

### 设计决策（队长独立完成，非 AI 生成）

1. ReAct 架构选型：DeepSeek function calling + 自研 6 步循环，不用 LangChain/AutoGen
2. 16 个工具 schema 定义（name/description/required 字段由人手写）
3. isWriteIntent 正则表达式调优（命中覆盖、误判排除）
4. Jaccard 去重阈值 0.7
5. ExperimentTask 状态机只接受 TODO/IN_PROGRESS/DONE/BLOCKED，拒绝 COMPLETED/已完成 等别名
6. 写操作步数上限 6（防止死循环）
7. 无 AI 时规则降级策略（不伪造结果）
8. Flyway migration 分层（V1 schema → V2~V15 业务扩展 → V17 演示数据）

---

## 队员 1

### 负责的前端目录

| 页面/模块 | 说明 |
|---|---|
| `pages/information/index.vue` | 赛题 3 核心页面：列表 Tab 分类过滤、纯净阅读器详情、手动录入弹窗（自动标签展示）、相似度去重红色提示、一键转换按钮（转待办/转日程）、状态标记 |
| `pages/assistant/` | AI 助手对话页：模型配置面板（默认收起）、引用标注【1】【2】显示、Markdown 渲染、历史对话、键盘回车发送 |
| `pages/dashboard/index.vue` | 工作台六大业务域卡片（学业进度/实验项目/综测档案/待办任务/未读通知/信息收件），自动调用 `/api/dashboard/overview` |
| `pages/experiment/index.vue` | 项目卡片 + 任务列表 + 状态彩色标签（已完成绿/进行中蓝/待办灰/阻塞红），目标/内容/要求/运行环境四要素展开 |
| `pages/academic/index.vue` | 学期 Tab 切换、加权平均分/绩点顶部展示、各科成绩表格 |
| `pages/assessment/index.vue` | 五大分类卡片 + 记录展开（编号/名称/分数/证明材料）、Excel 导出入口 |
| `pages/calendar/index.vue` | 月视图 + 周切换箭头居中 + 再次点击取消筛选 |
| `pages/admin/index.vue` | 综测审核台 + 学院范围/批量分配/转交/待审统计 + 学生名单导入确认 |
| `pages/import/index.vue` | 课表/成绩 Excel 导入 → 候选预览可修正 → 确认 → 写入 |
| `api/index.ts` | 后端 API 封装层，JWT header 自动注入，错误统一处理 |
| `layouts/components/stores/utils/` | Pinia store（user/info/task）、通用组件、请求封装、工具函数 |
| 全局视觉 | 校园蓝色系设计系统、背景动效、响应式布局（桌面+移动端）、全站字号与动效统一 |
| E2E | Playwright 关键路径脚本：`dsh-net.mjs` / `dsh-ui-interact.mjs` / `dsh-walkthrough.mjs` |

### 主要交付物

- 赛题 3 信息收件完整 UI（纯净阅读器 + 自动标签展示 + 相似度去重提示 + 一键转换按钮）
- AI 助手对话界面（模型配置面板、引用标注、键盘回车发送）
- 工作台总览（六大业务域自动聚合）
- 视觉系统（校园蓝色系 + 背景动效 + 响应式布局 + 移动端适配）
- Playwright E2E 关键路径（登录 → 导入 → 确认 → 查询 → 导出）
- 前端 API 封装层（JWT 自动注入、错误统一处理、Pinia store）

---

## 队员 2

### 负责的后端目录

| 包/Controller | 说明 |
|---|---|
| `academic/` 全部 | AcademicController + AcademicService：培养方案、18 门成绩、加权平均分/加权绩点实时计算（`grade_point * credit / 总学分`）、多学期趋势、关键词过滤、`GradeRequest` 导入 DTO、纯计算单测 |
| `assessment/` 全部 | AssessmentController + AssessmentService + 审核状态机：五大分类（MORAL/PHYSICAL/ART/INNOVATION/LABOR）、规则版本管理（rule_version=SDU-SC-ASSESS-2026-V1）、记录草稿→待审核→学院通过/退回、Excel 导出、审核员负责学院（多对多）、转交 + 批量分配留痕、待审统计、管理员学院管理页、学生学院导入确认 |
| `knowledge/` Snippets + ShareCode | KnowledgeSnippets（ngram 中文全文检索）、分享码（幂等可撤销、免登录只看摘要）、OCR 重建索引引导 |
| `importer/ImageScheduleTextParser` | Windows OCR 内联执行 + 按列聚类还原课表网格、星期识别增强（兼容时段后缀/括号备注/英文/空白字符）、网格课表多教师解析、双周/单周 weekType 字段贯穿 Candidate→Schedule |
| `importer/ImportConfirmIntegrationTest` | 导入完整链路集成测试 |
| `experiment/ExperimentDependencyIntegrationTest` | 实验依赖校验集成测试 |

### 负责的 Flyway migration

- V15：学院字典 + 学生学院归属 + 审核员负责学院（多对多）+ 待审统计 + 管理员学院管理页 + 学生学院导入确认（CSV）
- V17：**演示数据**（userId=1 学业 18 门 + 综测 16 条 + 实验 4 项目 + 日程 5 条 + 待办 3 条），按学院综测规则五大分类真实风格

### 主要交付物

- 综测五大分类完整建模 + 规则版本化 + 审核状态机（草稿→待审核→通过/退回）
- 导入链路候选→确认双写流程（Excel 表头自动识别 → 候选可修正 → 确认前人工校对）
- OCR 兜底策略（未配置 Tesseract 时明确降级，保留原始附件不伪造结果）
- 成绩计算纯函数单测（加权平均分、加权绩点、多学期对比）
- Playwright E2E 用例覆盖导入链路
- Flyway V15 学院维度迁移 + V17 演示数据
- 综测审核台管理员端（前端 + 后端接口）

---

## 时间线

| 阶段 | 时间 | 主要产出 |
|---|---|---|
| 框架搭建 | 11/12 ~ 11/20 | 队长：脚手架 + Flyway V1 + JWT 鉴权 + UserContext + 通用异常；队员 1：UniApp + Vue 3 + Pinia + Vite 工程 + 全局视觉；队员 2：Excel/PDF 导入框架雏形 |
| 功能开发 | 11/20 ~ 11/28 | 队长：information 核心 CRUD + experiment CRUD + knowledge + reminder；队员 1：工作台/信息收件/实验中心/学业/综测/日历页面；队员 2：academic 加权计算 + assessment 规则版本 + ImportService 主流程 |
| AI + ReAct | 11/28 ~ 12/02 | 队长：DeepSeek 接入 → AiChatClient.react() 6 步循环 → 写意图正则 → 11 工具 schema → execute() 4 写工具 → 自动标签两层 → Jaccard 去重 → 扩到 16 工具；队员 1：AI 助手对话页 + 信息收件自动标签展示 + 一键转换；队员 2：无 AI 降级策略确认 |
| 冲刺 + 迁移 | 12/02 ~ 12/04 | 队长：V16 + V17 + 循环依赖修复 + README/AI 声明；队员 1：视觉精修 + 响应式 + 管理员页 + Playwright；队员 2：V17 演示数据细调 + 导入链路 E2E + 成绩单测 |
| 录屏 + 提交 | 12/04 ~ 12/06 | 三人合力：按脚本录演示视频 + GitHub push + README 重写 + 成员分工文档 + 提交码力平台 |

---

## 协作约定

- 公共模型变更先更新 `docs/` 文档，跨模块引用用 ID 或 Service 接口，不复制表结构
- 禁止提交密钥、`.env`、真实学生隐私文件（`.gitignore` 已声明）
- 本地分工开发后统一推送到 master 分支（GitHub：https://github.com/LotusH-coder/sduzhihui）
- 关键路径 E2E 必须通过才能合并
- 赛后答辩时，队长讲整体架构 + ReAct 亮点；队员 1 讲交互设计 + 视觉系统；队员 2 讲导入链路 + 规则设计 + 数据准确性

---

## 模块归属矩阵

| 模块 | 队长 | 队员 1 | 队员 2 |
|---|---|---|---|
| AI ReAct 架构 | ● | ○（对话页） | |
| 信息收件（赛题 3） | ●（后端） | ●（前端） | |
| 自动标签 / 去重 | ● | ●（前端展示） | |
| 实验中心 | ●（后端） | ●（前端） | |
| 学业概览 | | ●（前端） | ●（后端计算） |
| 综测档案 | | ●（前端） | ●（后端规则 + 审核） |
| 导入器 / OCR | | ●（前端） | ●（后端） |
| 知识库 RAG | ●（后端） | | ●（检索算法） |
| 提醒 | ● | | |
| 鉴权 / 安全 | ● | | |
| 全局视觉 | | ● | |
| 飞书集成 | ● | | |
| 文档 / README | ● | | |
| E2E 测试 | | ● | ● |
| 演示数据 V17 | | | ● |
