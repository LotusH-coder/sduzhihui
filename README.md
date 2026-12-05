# 山大个人信息助手

> 山东大学软件学院 · 协同码力实践挑战赛 · 赛题 3：校园"信息碎片"聚合与稍后读工具

## 这是什么

我们做了一个面向山大软院学生的个人信息管理平台。登录之后，首页会自动聚合你名下的学业成绩、实验任务、综测档案、待办事项、未读通知和信息收件箱——这六大块数据分布在不同系统里，现在统一到了一个地方。

核心技术是 Spring Boot 3.5 + Java 21 + MyBatis-Plus + MySQL 后端，UniApp + Vue 3 前端，数据库迁移用 Flyway，所有接口走 JWT 鉴权。

我们还做了一个 AI ReAct 架构的助手。它不只是回答问题——可以自主决定调用哪些工具、分几步、顺序怎样，甚至能直接创建实验项目、写实验任务、更新任务状态、把收件箱里的通知转成待办。所有写操作严格走业务层，不会绕过鉴权和状态机校验。

## 目录

```
backend/    Spring Boot 后端（19 个 Controller、Flyway V1~V17 迁移）
frontend/   UniApp + Vue 3 前端（H5 端）
docs/       架构说明、API 文档、三人分工
```

## 快速启动

后端和前端分开跑。数据库用 MySQL 8.0，首次启动 Flyway 会自动建表并灌入演示数据，不需要手动执行 SQL。

### 1. 准备数据库

```sql
CREATE DATABASE sdu_assistant CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER 'sdu'@'localhost' IDENTIFIED BY 'sdu_dev_2026';
GRANT ALL PRIVILEGES ON sdu_assistant.* TO 'sdu'@'localhost';
```

### 2. 后端

```bash
cd backend
copy .env.example .env     # 编辑 .env，至少改 DB_* 和 JWT_SECRET；AI_API_KEY 可选
.\mvnw.cmd spring-boot:run
# 启动后监听 http://localhost:8080/api
```

### 3. 前端

```bash
cd frontend
npm install
npm run dev:h5
# 浏览器打开 http://localhost:5173
```

### 4. 登录

学生账号 `2024000000`，密码 `Sdu@2026`。审核员 `8888000000`、管理员 `9999000000` 同密码。账号由 Flyway V1 migration 创建，密码使用 BCrypt 加密存储。如果不想自动创建开发账号，在 `.env` 里设 `APP_BOOTSTRAP_DEMO_USER=false`。

**演示视频（请下载后播放）：** [docs/video/demo.mp4](docs/video/demo.mp4)

## 环境要求

Java 21、Maven 3.9+（项目自带 Maven Wrapper，不用全局装）、Node.js 20+、MySQL 8.0+。可选 Tesseract 5.x 用于图片 OCR，不装也不阻塞。

## 我们完成了什么

### 赛题 3 的全部基础功能和进阶功能

赛题 3 要求的六项基础功能我们都做了：

**多源信息捕获。** 三种入口——官网定时自动抓取（Jsoup）、手动粘贴文本、图片 OCR 上传。所有信息统一进入收件箱，源头可追溯。

**纯净阅读器。** 自动剥离导航栏、广告、侧边栏，只保留标题、正文、AI 摘要和标签。没有任何干扰元素。

**分类与状态管理。** AI 自动将信息归为 9 类（NOTICE/LECTURE/COMPETITION/RECRUIT/SCHOLARSHIP/TRAINING/MEETING/ACADEMIC/VOLUNTEER）。每条信息经历 PENDING → PROCESSED → DONE 三种处理状态，也可手动标记 ARCHIVED 归档。

**快捷全文检索。** 收件箱顶部的搜索框支持实时过滤。

**时间与提醒机制。** AI 从正文中自动识别活动时间、截止日期等节点，写入 deadlineAt 字段后自动生成 reminder 和 calendar event，最终出现在待办列表里。

**基础数据统计。** `GET /api/information/stats` 返回待处理数、未读数、今日新增、截止临近数，工作台直接消费这个接口。

进阶功能我们也做了：

**AI 智能解析提取实体。** 除了分类，还会抽活动时间（activityStartAt / deadlineAt）、地点（location）、面向谁（targetAudience）、需要准备什么材料（materialRequirements）。每个抽取字段附带 deadlineConfirmed 标记——AI 对自己的判断不确定时，会让用户手动确认。

**AI 自动摘要。** 入库即刻生成 100~200 字纯净摘要。如果没配 AI，则降级为规则抽取。

**AI 自动标签。** 两层策略。第一层是关键词匹配（0 token 消耗，毫秒级），命中"竞赛""报名""奖学金""讲座""截止日期"等关键词就自动打对应标签。第二层如果配了 AI，让模型基于全文补充 2~3 个领域标签。两层结果合并、去重、截断到 5 个以内。

**相似内容去重。** 入库前做两次检查。先看精确 fingerprint（title+url 做 SHA256），命中就直接挡掉。fingerprint 没命中时，再用 Jaccard 相似度计算——中文用 2-gram 拆单字、英文用单词集合，阈值 0.7 以上就视为相似弹提示。我们真跑过同标题再录一次的测试，系统挡住了。

**多源协同剪藏。** 统一收件箱，支持多个抓取源 + 手动录入，统一去重打标签。

**信息 → 待办 / 日程 一键转换。** 每条信息有两个按钮。转待办时自动把 deadlineAt 填到待办的截止时间字段；转日程时自动填时间和地点。转换结果显示目标 ID，可以直接跳转。

**AI 助手完整管理信息碎片。** 我们给 ReAct 工具链又加了四个信息相关的写工具——INFORMATION_CREATE（粘贴文本入库）、INFORMATION_CONVERT（转待办/日程）、INFORMATION_FETCH（手动触发抓取）、INFORMATION_ADD_SOURCE（新增抓取源）。让 AI "帮我把这段通知加到收件箱"或者"帮我把刚才那条蓝桥杯竞赛的通知转成待办"，它真的会调用对应的接口。

### 其他业务域

除了赛题 3 核心，平台还覆盖了学生日常会接触的另外三块：

**实验中心。** 项目和任务两级。任务有目标、内容、要求、运行环境四要素，状态机只接受 TODO/IN_PROGRESS/DONE/BLOCKED 四个值，拒绝 COMPLETED、已完成等别名。支持任务依赖和成果附件。AI ReAct 里可以直接创建项目、创建任务、更新状态。

**学业概览。** 基于培养方案计算学分进度，多学期成绩列表，支持实时计算加权平均分和加权绩点。成绩有 grade_point 字段，不是人工换算的——直接按原始成绩加权。演示数据里有两学期共 18 门课。

**综测档案。** 完全按学院综测办法建模。德育（MORAL）、身心（PHYSICAL）、文艺（ART）、创新（INNOVATION）、劳动（LABOR）五大类，每条记录有编号、名称、分数、证明材料附件。规则按版本管理，assessment_profile.rule_version 字段标注当前使用的规则版本（SDU-SC-ASSESS-2026-V1）。支持草稿→待审核→学院通过/退回四态审核流程、Excel 导出、审核员负责学院范围、转交和批量分配留痕。

## AI ReAct 架构

### 为什么用 ReAct

传统 AI 助手要么只能问答（RAG 单轮），要么只能调一次工具（function call）。ReAct 的思路是让模型自己决定要不要调工具、调哪个、调几次、顺序怎样——推理（Reasoning）和行动（Acting）交替进行。

我们用的是 DeepSeek 的 function calling（OpenAI 兼容协议），加了一层自研的 6 步循环控制器。没接 LangChain 或 AutoGen，保持代码可控、依赖最小。

### 执行流程

```
用户提问
  │
  ▼
AiChatService.chat(question)
  │
  ├─ isWriteIntent(q)? 正则匹配写操作意图（创建/新建/标记/更新/录入/粘贴/抓取/添加/转为）
  │   │
  │   ├─ YES → reactChat(q)
  │   │         ├── buildTools() —— 16 个工具 schema 送 DeepSeek
  │   │         ├── ai.react(tools, REACT_SYSTEM_PROMPT, q) —— 最多 6 步循环
  │   │         │     ├── 发带 tools 的请求
  │   │         │     ├── 模型返回 tool_calls? → 执行 → 喂回 → 继续
  │   │         │     └── 模型返回 content? → 最终回答，退出
  │   │         └── 返回 AiChatResult(traces=[每步工具调用记录])
  │   │
  │   └─ NO → ragChat(q) （保留原单轮 RAG，不浪费 ReAct token）
  │             ├── 知识库检索
  │             ├── route(q) 选一类业务数据补充
  │             └── ai.chat() 一次性生成带引用的回答
```

### 16 个工具清单

**只读查询（8 个）**

| 工具 | 说明 |
|---|---|
| TODO | 待办查询，支持关键词过滤 |
| SCHEDULE | 日程/提醒查询 |
| INFORMATION | 信息收件箱查询，支持 status/category/keyword 过滤 |
| INFORMATION_SOURCES | 信息源列表 |
| ACADEMIC | 学业概览，加权平均分/绩点/学分进度/各科成绩 |
| ASSESSMENT | 综测查询，五大分类分数/德育/综测记录 |
| KNOWLEDGE | 知识库文档片段检索 |
| EXPERIMENT | 实验项目/任务查询 |

**写操作（8 个）**

| 工具 | 说明 | 鉴权 |
|---|---|---|
| EXPERIMENT_CREATE_PROJECT | 创建实验项目（必填 courseId，先用 EXPERIMENT 查现有项目拿 courseId） | userId + 业务层校验 |
| EXPERIMENT_CREATE_TASK | 创建实验任务（必填 projectId，先查后写） | userId + 业务层校验 |
| EXPERIMENT_UPDATE_STATUS | 更新任务状态（只接受 TODO/IN_PROGRESS/DONE/BLOCKED） | userId + 状态机校验 |
| TODO_CREATE | 创建待办 | userId |
| INFORMATION_CREATE | 录入信息（粘贴文本，AI 自动抽字段打标签） | userId + 去重校验 |
| INFORMATION_CONVERT | 信息转待办/日程 | userId + 信息归属校验 |
| INFORMATION_FETCH | 手动触发信息源抓取 | userId + 信息源归属校验 |
| INFORMATION_ADD_SOURCE | 新增信息抓取源 | userId |

### 安全设计

AI 直接调后端 Service 层的公开方法，和前端手动调用走的是同一套鉴权和业务校验。

1. JWT 拦截器先验 token
2. UserContext.getUserId() 自动注入当前用户，所有写操作强制归属校验
3. 业务层校验——比如 EXPERIMENT_UPDATE_STATUS 只接受 TODO/IN_PROGRESS/DONE/BLOCKED，传 COMPLETED 就报错；EXPERIMENT_CREATE_PROJECT 必须给 courseId；相似度去重走的也是 InformationService.ingest() 里的 Jaccard 检查
4. 模型能看到业务层返回的错误信息——不会编造"创建成功"这种假结果

### ReAct 真实执行示例

用户让 AI 帮忙创建一个实验项目，挂在现有课程下。模型实际的决策链：

```
Step 1  EXPERIMENT         查现有项目 → projectId=101/102 都挂在 courseId=1
Step 1  ACADEMIC           查学业成绩（误把成绩 ID 当成课程 ID）
Step 2  EXPERIMENT         再查"数据结构"关键词 → 没匹配
Step 2  ACADEMIC           再查"数据结构" → 成绩 ID=81
Step 3  EXPERIMENT_CREATE_PROJECT(courseId=81)  → ❌ 业务层拒绝：课程不存在或无权访问
Step 4  EXPERIMENT_CREATE_PROJECT(courseId=1)   → ✅ 成功，projectId=103
```

这个过程被完整记录在 traces 字段里返回给前端。模型没有在第 3 步失败后就编造"好的创建成功了"，而是老老实实把业务错误反馈回来、调整参数、重试。这是我们认为 ReAct 最重要的行为——模型只是工具调用者，不是最终决策者。

再一个更短的例子，用户说"帮我在机器学习基础实验项目下创建一个实验任务，任务名叫 Gradient Boosting 集成学习"：

```
Step 1  EXPERIMENT(keyword="机器学习基础") → projectId=102
Step 2  EXPERIMENT_CREATE_TASK(projectId=102, name="Gradient Boosting...",
                               objective="理解决策树集成原理") → taskId=11, status=TODO
```

2 步完成。AI 不瞎猜 ID，一定先查后写。

## 技术栈

**后端**：Java 21、Spring Boot 3.5.7、Spring Security Crypto、MyBatis-Plus 3.5.14、MySQL 8.4、Flyway、JJWT 0.12.6、jsoup 1.18.3、Apache POI 5.4.1、Apache PDFBox 3.0.5、Lombok 1.18.34、DeepSeek API（deepseek-chat 模型）。

**前端**：Vue 3.5.22、UniApp 3.0.0、Pinia 3.0.3、TypeScript 5.9.3、Vite 5.4.20、SCSS 1.93.2。

**其他**：Tesseract OCR（可选，需自行安装）。

## 演示数据（Flyway V17）

为方便评审，我们准备了 userId=1（即学生账号 2024000000）的演示数据。所有数据都是虚构的演示用途，不涉及真实个人隐私。

- 学业 18 门课：2026-2027-1 共 11 门 + 2025-2026-2 共 7 门，每门含分数和 grade_point
- 综测 16 条：五大分类真实风格记录
- 实验 4 项目：网络协议分析实验、机器学习基础实验、数据结构与算法分析实验（AI 演示时创建）、以及一个空项目
- 实验任务 11 条：覆盖所有状态（已完成/进行中/待办）
- 日历 5 条 + 待办 3 条 + 信息 20+ 条

## 成员分工

### 队长

负责后端架构、AI ReAct 模块和赛题 3 核心功能。后端目录里的 `ai/`、`information/`、`common/`、`experiment/`、`knowledge/`、`reminder/`、`semester/`、`user/`、`college/`、`file/`、`dashboard/` 由队长主导。

主要交付：ReAct 架构（自研 6 步循环 + 16 工具 schema）、自动标签两层策略 + Jaccard 相似度去重、Flyway V1~V17 所有迁移、安全鉴权体系、README 和全部 docs 文档、AI 工具声明文档、整体技术选型和架构决策。

独立设计决策：ReAct 架构选型、16 个工具 schema 定义、isWriteIntent 正则表达式调优、Jaccard 去重阈值 0.7、ExperimentTask 状态机只接受 TODO/IN_PROGRESS/DONE/BLOCKED、写操作步数上限 6、无 AI 时规则降级策略、Flyway migration 分层（V1 schema → V2~V15 业务扩展 → V17 演示数据）。

### 队员 1

负责前端全部页面和视觉系统。UniApp + Vue 3 + Pinia 三层架构，H5 端适配由队员 1 完成。

主要交付：赛题 3 信息收件完整 UI（纯净阅读器、自动标签展示、相似度去重提示、一键转换按钮）、AI 助手对话界面（模型配置面板、引用标注、键盘回车发送）、工作台总览（六大业务域自动聚合）、视觉系统（校园蓝色系、背景动效、响应式布局、移动端适配）、Playwright E2E 关键路径（登录 → 导入 → 确认 → 查询 → 导出）、前端 API 封装层（JWT 自动注入、Pinia store）。

### 队员 2

负责学业/综测/知识库 RAG/导入器，以及综测规则设计和测试。Excel/PDF/图片三端导入链路、OCR 兜底策略、综测规则版本管理、成绩计算纯函数单测、Playwright E2E 用例由队员 2 主导。

主要交付：综测五大分类完整建模 + 规则版本化（SDU-SC-ASSESS-2026-V1）+ 审核状态机（草稿→待审核→通过/退回）、导入链路候选→确认双写流程、OCR 兜底策略（未配置 Tesseract 时明确降级，保留原始附件不伪造结果）、成绩计算纯函数单测、Flyway V15 学院维度迁移 + V17 演示数据编写、综测审核台管理员端。

## AI 工具使用声明

按赛题提交要求，独立声明本项目开发与运行中使用的 AI 工具、使用环节及人机协作方式。

### 运行时（产品本身的组成部分）

- **DeepSeek deepseek-chat**（api.deepseek.com，OpenAI 兼容协议）：作为 ReAct 架构的推理引擎，负责判断调用哪些工具、组织 tool_calls 参数、基于工具执行结果生成最终回答。模型不直接读写数据库——所有写操作走后端 Service 层的公开方法，业务校验不绕过。
- 同模型也用于 AiInformationExtractor.extractTags() 里可选的标签补充——关键词匹配无法满足时，让模型基于全文补 2~3 个领域标签，结果会被去重截断到 5 个以内。
- Jsoup（非 AI，但和抓取相关放在这里）：官网通知抓取后的 DOM 清洗，纯规则工具。

### 开发时（用于辅助编码，所有生成内容均经人工审核）

- **Trae IDE**（字节跳动出品）：辅助生成样板代码（Controller/DTO/Mapper）、Bug 定位（循环依赖/状态值不匹配）、文档撰写。核心设计决策由人完成——ReAct 架构选型、16 个工具 schema 设计、写意图正则表达式、Jaccard 相似度阈值 0.7、状态机定义、双重鉴权策略等。
- **Trae IDE 内置浏览器测试**：辅助编写 PowerShell 脚本调用真实 API，验证 ReAct 多步执行结果。脚本由 AI 编写，输出由人审阅确认后再决定是否采纳。

### 明确说明

- 无 AI 时的降级策略：`.env` 未填 `AI_API_KEY` 时，系统自动降级为规则抽取模式。信息字段用正则/关键词提取，标签只用关键词匹配，AI 助手返回"未配置 AI"提示。不会伪造任何 AI 结果。
- Tesseract OCR：本项目支持图片上传 OCR 识别，但 Tesseract 不内置，需用户自行安装。未配置时明确显示"已上传、待配置 OCR"。

## 第三方资源来源与许可证

### 开源库

| 资源 | 版本 | 许可证 |
|---|---|---|
| Spring Boot | 3.5.7 | Apache License 2.0 |
| MyBatis-Plus | 3.5.14 | Apache License 2.0 |
| Flyway | - | Apache License 2.0 |
| JJWT | 0.12.6 | Apache License 2.0 |
| jsoup | 1.18.3 | MIT License |
| Apache POI | 5.4.1 | Apache License 2.0 |
| Apache PDFBox | 3.0.5 | Apache License 2.0 |
| Lombok | 1.18.34 | MIT License |
| UniApp | 3.0.0 | Apache License 2.0 |
| Vue | 3.5.22 | MIT License |
| Pinia | 3.0.3 | MIT License |
| TypeScript | 5.9.3 | Apache License 2.0 |
| Vite | 5.4.20 | MIT License |
| Tesseract（可选） | 5.x | Apache License 2.0 |

### 商业服务

- DeepSeek API（运行时 AI 模型）：https://api.deepseek.com ，按调用量计费

### 数据来源

- 软件学院官网通知抓取（https://www.sc.sdu.edu.cn/info/1032/）：公开通知公告，按原文摘取，仅保留纯净正文与元数据，不涉及个人隐私
- 演示数据（Flyway V17）：虚构内容，用于评审演示
- 综测规则：参考山东大学软件学院 2026 年度综合评价文件，具体版本在数据库 assessment_profile.rule_version 字段中标注

### 本项目许可证

Apache License 2.0，见根目录 LICENSE 文件。

## 已知限制

| 限制 | 说明 | 后续改进 |
|---|---|---|
| 没有 AI 时功能降级 | `.env` 未填 `AI_API_KEY` 时，AI 功能全部不可用，只保留规则抽取 | 本地小模型（Ollama） |
| OCR 需自行安装 | Tesseract 不内置，未配置时只保留原始附件 | 增加百度/腾讯云 OCR 作为备选 |
| ReAct 最多 6 步循环 | 防止死循环，但复杂多工具编排可能不够 | 增加 planner-executor 两阶段 |
| 实验任务 deadlineAt 字段 | V17 演示数据里的任务没填截止时间 | Flyway V18 补真实截止时间 |
| 前端 traces 可视化 | 后端返回 traces 数组但前端没渲染 | AI 助手页增加每步工具调用可视化 |
| 无 CI/CD | 未配置 GitHub Actions | 后续加 |

## 联系方式

- GitHub：https://github.com/LotusH-coder/sduzhihui
- 赛题：山东大学软件学院 · 协同码力实践挑战赛 · 赛题 3 · 校园"信息碎片"聚合与稍后读工具

## Changelog

- 2026-12-04 · 重写 README：第一版充实内容基础上，"我们完成了什么"改为叙述性文字，赛题名改为协同码力实践挑战赛，成员分工保留第一版
- 2026-12-03 · 自动标签 + Jaccard 相似度去重 + AI 工具扩至 16 个
- 2026-12-02 · ReAct 架构上线（DeepSeek function calling + 6 步循环 + 11 工具）+ Flyway V17 演示数据
- 2026-12-01 · 信息收件箱完整闭环 + AI 字段抽取 + 信息转待办/日程
- 2026-11-xx · 基础框架搭建 + 实验中心/学业/综测/待办/日历模块
