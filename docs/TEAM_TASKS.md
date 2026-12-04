# 成员分工与贡献（三人）

> 山东大学软件学院 2026 校内赛 · 赛题 3：校园"信息碎片"聚合与稍后读工具

## 黄永康 · 后端架构负责人 + AI ReAct + 赛题 3 核心

**职责范围**：项目脚手架、数据库迁移、安全鉴权、AI 模块全链路、信息收件箱（赛题 3 核心）、实验中心、飞书集成、生产部署、CI/CD、README/架构文档。

### 后端目录

| 模块 | 路径 | 说明 |
|---|---|---|
| AI ReAct 架构 | `ai/service/AiChatClient.java` | DeepSeek function calling + 最多 6 步循环，自研而非 LangChain |
| AI 路由与工具 | `ai/service/AiChatService.java` | 写意图正则路由、buildTools() 16 工具 schema、dispatch 分流 |
| AI 业务执行 | `ai/service/AiQueryService.java` | 16 工具的 invoke/execute 实现，8 只读 + 8 写 |
| 信息收件箱 | `information/` | 赛题 3 核心：CRUD + 自动标签 + Jaccard 去重 + 字段抽取 + 信息转待办/日程 |
| AI 信息抽取 | `information/service/AiInformationExtractor.java` | 结构化字段抽取 + extractTags() 两层自动标签 |
| 信息抓取 | `information/service/InformationFetchService.java` | jsoup 定时/手动抓取 + 指数退避重试 |
| 实验中心 | `experiment/` | 项目/任务/依赖/成果，状态机 TODO→IN_PROGRESS→DONE/BLOCKED |
| 统一框架 | `common/` | 全局异常、鉴权拦截器、Jackson 配置、JWT 工具 |
| 数据库迁移 | `resources/db/migration/` | Flyway V1 ~ V17，其中 V17 为演示数据（学业 18 门/综测 16 条/实验 4 项目） |
| OCR | `importer/service/ImageScheduleTextParser.java` | Windows OCR 内联执行 + 课表按列聚类还原 |

### 主要交付物

- **ReAct 架构**（核心亮点）：16 工具、写意图路由、业务校验不绕过、失败自动恢复
- **赛题 3 完整闭环**：多源抓取 → 纯净阅读器 → AI 自动摘要/标签 → 去重 → 转待办/日程
- **19 个 Controller** 全部 JWT + UserContext 鉴权
- **README.md**（本次提交）、架构图、AI 使用声明

---

## 朱玉丰 · 前端负责人 + 赛题 3 UI + 视觉设计

**职责范围**：UniApp + Vue 3 + Pinia 前端全部页面，赛题 3 信息收件箱 UI、AI 助手对话界面、管理员页、视觉系统、Playwright E2E。

### 前端目录

| 模块 | 路径 | 说明 |
|---|---|---|
| 信息收件箱 UI | `pages/information/index.vue` | 列表/详情/录入/分类 Tab/标签/搜索/状态过滤/转待办按钮 |
| AI 助手对话 | `pages/assistant/` | ReAct traces 展示、模型配置面板、对话历史、引用标注 |
| 工作台 | `pages/dashboard/index.vue` | 六大业务域卡片、AI 汇总统计 |
| 实验中心 | `pages/experiment/index.vue` | 项目卡片 + 任务列表 + 状态标签彩色化 |
| 学业概览 | `pages/academic/index.vue` | 学期切换 + 加权平均分/绩点 + 各科成绩 |
| 综测档案 | `pages/assessment/index.vue` | 五大分类卡片 + 记录展开 + Excel 导出入口 |
| 日历/待办 | `pages/calendar/index.vue` / `pages/tasks/index.vue` | 月视图 + 周切换 + 筛选 |
| 管理员页 | `pages/admin/index.vue` | 综测审核台 + 学院分配 + 批量转交 |
| 导入页 | `pages/import/index.vue` | 课表/成绩 Excel 导入 → 候选确认 → 写入 |
| 通用层 | `layouts/components/stores/utils/api/` | Pinia store、API 封装、通用组件、校园视觉系统 |

### 主要交付物

- **赛题 3 UI**：纯净阅读器、自动标签展示、相似度去重提示、一键转换按钮
- **视觉系统**：校园蓝色系、背景动效、响应式布局、移动端适配
- **AI 助手页**：模型配置、对话气泡、引用【1】【2】标注、每步工具调用可视化
- **Playwright E2E**：登录→导入→确认→查询→导出 完整链路

---

## 郑竣豪 · 数据负责人 + 学业综测实验 + 规则设计

**职责范围**：学业中心、综测中心、实验导入器、Excel/PDF/图片 OCR 导入、知识库 RAG、规则文档、测试单测、真实风格演示数据。

### 后端目录

| 模块 | 路径 | 说明 |
|---|---|---|
| 学业中心 | `academic/` | 培养方案、18 门成绩、加权平均分/绩点实时计算、多学期趋势 |
| 综测中心 | `assessment/` | 五大分类规则、审核状态机、Excel 导出、学院维度、审核历史留痕 |
| 知识库 RAG | `knowledge/` | PDF/TXT/MD 提取、ngram 中文全文检索、检索式问答、分享码 |
| 导入器 | `importer/` | 课表/成绩 Excel 解析 → 候选 → 人工确认 → 写入；表头自动识别 |
| 文件服务 | `file/` | SHA-256 去重、在线预览、存储适配器 |
| 飞书集成 | `lark/` | 飞书云文档/云表格读取、多维表格同步、飞书身份登录 |

### 主要交付物

- **赛题 3 演示数据**（Flyway V17）：真实风格综测 16 条、学业 18 门、实验 4 项目 11 任务
- **综测规则**：按山东大学软件学院 2026 年度综测文件建模（MORAL/PHYSICAL/ART/INNOVATION/LABOR 五类）
- **导入链路**：Excel/PDF/图片三端入库，候选→确认双写，OCR 降级策略
- **单测 + 集成测试**：成绩计算纯函数单测、导入链路集成测试、Playwright E2E

---

## 协作约定

1. **git 工作流**：每人在本地开发后由 黄永康 统一推送 master（本次 50 个 commit 均由黄永康提交）。正式 GitHub PR 流程可在赛后接入。
2. **公共模型**变更先同步 `docs/` 文档，跨模块引用用 ID/Service 接口，不复制表结构。
3. **禁止提交**：密钥、`.env`、真实学生隐私文件（`.gitignore` 已声明）、比赛过程文档。
4. **赛题 3 模块**（information/ai）由三人共同负责：黄永康写后端 ReAct/抽取/去重逻辑，朱玉丰写前端 UI，郑竣豪写演示数据/OCR 兜底策略。

---

## 模块与人员速查表

| 模块 | 黄永康 | 朱玉丰 | 郑竣豪 |
|---|---|---|---|
| 安全鉴权 / JWT | ● | | |
| AI ReAct 架构 | ● | ●（对话 UI） | |
| 信息收件箱（赛题 3） | ●（后端逻辑） | ●（UI） | ●（OCR/数据） |
| 实验中心 | ● | ● | |
| 学业中心 | | | ● |
| 综测中心 | ●（审核/学院） | ● | ●（规则/计算） |
| 知识库 RAG | | | ● |
| 导入器 / OCR | ●（OCR 解析） | | ●（Excel 表头识别） |
| 前端通用层 | | ● | |
| Playwright E2E | | ● | |
| 飞书集成 | | | ● |
| README / 架构文档 | ● | | |
| 数据库迁移 V1~V17 | ● | | ●（V17 数据） |
