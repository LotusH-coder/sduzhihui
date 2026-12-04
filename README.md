# 山大个人信息助手（SDU Personal Assistant）

> 2026 山东大学软件学院校内赛 · 赛题 3：**校园"信息碎片"聚合与稍后读工具**
>
> 基于 Spring Boot 3 + UniApp 的全栈个人信息管理平台，以 **AI ReAct（Reasoning + Acting）** 架构驱动，覆盖信息碎片聚合、实验中心、学业概览、综测档案四大业务域。

---

## ✨ 项目亮点

| 亮点 | 说明 |
|---|---|
| **赛题 3 完整闭环** | 多源信息捕获 → 纯净阅读器 → AI 自动摘要/标签 → 相似度去重 → 信息转待办/日程 → 时间提醒 |
| **AI ReAct 架构** | DeepSeek function calling，最多 6 步循环自主选择工具，16 个工具（8 只读 + 8 写），写意图正则路由，业务校验不绕过，失败自动恢复 |
| **四大业务域** | 信息收件 · 实验中心 · 学业概览 · 综测档案，数据互操作，AI 可跨域编排 |
| **真实演示数据** | Flyway V17 自动灌入：学业 18 门课（2 学期带绩点）、综测 16 条（五大分类）、实验 4 项目 11 任务、信息 20+ 条 |
| **安全鉴权** | JWT + UserContext 自动注入 userId，写操作强制鉴权，业务层状态机保护（不合法状态拒绝写入） |

---

## 🎯 赛题 3 功能清单（全部已实现）

### 基础功能

| 功能 | 实现方式 |
|---|---|
| 多源信息捕获 | 官网定时抓取（Jsoup）+ 手动粘贴 + 图片 OCR 上传 |
| 纯净阅读器 | 自动去除导航/广告/侧边栏，只保留标题/正文/摘要/标签 |
| 分类与状态管理 | AI 自动抽取 9 类分类（NOTICE/LECTURE/COMPETITION/RECRUIT/SCHOLARSHIP/TRAINING/MEETING/ACADEMIC/VOLUNTEER），6 种处理状态（PENDING/PROCESSED/REGISTERED/DONE/ARCHIVED/EXPIRED） |
| 快捷全文检索 | `GET /api/information?query=关键词` 实时过滤 |
| 时间与提醒机制 | 信息中自动抽取 deadlineAt → 生成 reminder + calendar event → 待办列表联动 |
| 基础数据统计 | 待处理数/未读数/今日新增/截止临近数 实时统计 |

### 进阶功能（本次实现）

| 功能 | 实现方式 |
|---|---|
| AI 智能解析提取实体 | 分类 category、活动时间 activityStartAt/deadlineAt、地点 location、受众 targetAudience、材料要求 materialRequirements |
| AI 自动摘要 | 入库即生成 100-200 字纯净摘要（无 AI 时降级为规则抽取） |
| **AI 自动标签** | 两层策略：① 关键词匹配快速打基础标签（0 token） ② AI 补充 2-5 个领域标签（可选） |
| **相似内容去重** | 精确 fingerprint（title+url SHA256）+ 中文 2-gram / 英文词的 Jaccard 相似度（>0.7 视为相似） |
| 多源协同剪藏 | 统一收件箱，支持多个抓取源 + 手动录入，统一去重打标签 |
| **AI 助手完整管理** | INFORMATION_CREATE / INFORMATION_CONVERT / INFORMATION_FETCH / INFORMATION_ADD_SOURCE 四个工具进入 ReAct 工具链 |

### 信息 → 其他实体 一键转换

```
信息收件箱 ──一键转──▶ 待办任务（自动填 deadlineAt）
   │
   └──一键转──▶ 日历日程（自动填时间/地点）
```

---

## 🤖 AI ReAct 架构

### 架构图

```
用户问题
  │
  ▼
AiChatService.chat(question)
  │
  ├─ isWriteIntent(q)? 正则匹配写操作意图（创建/新建/标记/更新/录入/粘贴/抓取/添加）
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
| EXPERIMENT_CREATE_PROJECT | 创建实验项目（必填 courseId） | userId + 业务层校验 |
| EXPERIMENT_CREATE_TASK | 创建实验任务（必填 projectId） | userId + 业务层校验 |
| EXPERIMENT_UPDATE_STATUS | 更新任务状态（只接受 TODO/IN_PROGRESS/DONE/BLOCKED） | userId + 状态机校验 |
| TODO_CREATE | 创建待办 | userId |
| **INFORMATION_CREATE** | 录入信息（粘贴文本，AI 自动抽字段打标签） | userId + 去重校验 |
| **INFORMATION_CONVERT** | 信息转待办/日程 | userId + 信息归属校验 |
| **INFORMATION_FETCH** | 手动触发信息源抓取 | userId + 信息源归属校验 |
| **INFORMATION_ADD_SOURCE** | 新增信息抓取源 | userId |

### 安全设计

- **双重鉴权**：① 拦截器验证 JWT → ② UserContext.getUserId() 自动注入，所有写操作强制归属校验
- **业务校验不绕过**：AI 工具层调用的就是 Service 层的公开方法，同样经过业务校验（如 EXPERIMENT_UPDATE_STATUS 状态机、EXPERIMENT_CREATE_PROJECT courseId 必填）
- **写操作有上限**：最多 6 步循环防止死循环；每步结果都会回传模型，模型能看到业务错误并调整

### ReAct 真实执行示例

**用户：帮我在机器学习基础实验项目下创建一个实验任务，任务名叫 Gradient Boosting 集成学习，目标是理解决策树集成原理**

```
Step 1  模型自主判断需要 projectId → 调用 EXPERIMENT(keyword="机器学习基础")
       → 返回 projectId=102、所有任务列表

Step 2  模型拿到 projectId → 调用 EXPERIMENT_CREATE_TASK(
          projectId=102, name="Gradient Boosting 集成学习",
          objective="理解决策树集成原理"
        )
       → 写入成功，taskId=11，status=TODO

最终回答：创建成功，所属项目「机器学习基础实验」，任务 ID 11，状态 TODO
```

---

## 🗂 四大业务域

### 1. 信息收件箱（赛题 3 核心）

| 模块 | 接口 | 说明 |
|---|---|---|
| 列表查询 | `GET /api/information` | 支持 status/category/query/limit 过滤，返回纯净阅读器结构 |
| 详情 | `GET /api/information/{id}` | 完整正文 + AI 摘要 + 标签 + 元数据 |
| 手动录入 | `POST /api/information` | 粘贴文本 → AI 自动抽字段 + 打标签 + 查重 |
| 信息源管理 | `GET/POST /api/information/sources` | 多个自动抓取源 |
| 手动抓取 | `POST /api/information/sources/{id}/fetch` | 重新拉取 |
| 状态更新 | `PUT /api/information/{id}/status` | PENDING → PROCESSED → DONE |
| 信息转待办 | `POST /api/information/{id}/convert?target=TODO` | 一键转换 |
| 信息转日程 | `POST /api/information/{id}/convert?target=CALENDAR` | 一键转换 |
| 标签管理 | `POST/DELETE /api/information/{id}/tags` | 手动补充标签 |
| 统计 | `GET /api/information/stats` | pending/unread/todayNew/dueSoon |

### 2. 实验中心

- 实验项目管理（创建/查询/课程关联）
- 实验任务管理（CRUD、状态机 TODO→IN_PROGRESS→DONE/BLOCKED）
- 任务四要素：目标 objective / 内容 content / 要求 requirements / 运行环境 environment
- 任务依赖与成果提交

### 3. 学业概览

- 培养方案 + 已修学分进度
- 多学期成绩（分数 + grade_point）
- 加权平均分 / 加权绩点实时计算
- 课程关键词过滤

### 4. 综测档案

- 五大分类：德育 MORAL / 身心 PHYSICAL / 文艺 ART / 创新 INNOVATION / 劳动 LABOR
- 每条记录：编号 + 名称 + 分数 + 证明材料
- 按学院综测规则版本管理

---

## 🏗 技术栈

### 后端

| 技术 | 版本 | 许可证 | 用途 |
|---|---|---|---|
| Java | 21 | Oracle OpenJDK | 运行时 |
| Spring Boot | 3.5.7 | Apache 2.0 | 应用框架 |
| Spring Security Crypto | - | Apache 2.0 | 密码加密 |
| MyBatis-Plus | 3.5.14 | Apache 2.0 | ORM |
| MySQL | 8.4 | GPL | 数据库 |
| Flyway | - | Apache 2.0 | 数据库迁移（V1-V17） |
| JJWT | 0.12.6 | Apache 2.0 | JWT 令牌 |
| jsoup | 1.18.3 | MIT | 网页抓取与清洗 |
| Apache POI | 5.4.1 | Apache 2.0 | Excel 导入 |
| Apache PDFBox | 3.0.5 | Apache 2.0 | PDF 文本提取 |
| Lombok | 1.18.34 | MIT | 代码简化 |
| DeepSeek API | - | 商业 API | AI 模型（deepseek-chat） |

### 前端

| 技术 | 版本 | 许可证 | 用途 |
|---|---|---|---|
| Vue | 3.5.22 | MIT | 前端框架 |
| UniApp | 3.0.0 | Apache 2.0 | 多端适配（H5/微信小程序） |
| Pinia | 3.0.3 | MIT | 状态管理 |
| TypeScript | 5.9.3 | Apache 2.0 | 类型安全 |
| Vite | 5.4.20 | MIT | 构建工具 |
| SCSS | 1.93.2 | MIT | CSS 预处理 |

---

## 🚀 运行环境与启动步骤

### 环境要求

| 依赖 | 最低版本 | 备注 |
|---|---|---|
| Java | 21 | 推荐 OpenJDK 21 |
| Maven | 3.9+ | 项目附 Maven Wrapper，无需全局安装 |
| Node.js | 20+ | LTS 版本 |
| MySQL | 8.0+ | 数据库名 `sdu_assistant`，字符集 utf8mb4 |
| npm | 随 Node.js | pnpm/yarn 也可 |
| 可选：Tesseract | 5.x | OCR 图片文字识别；未配置时明确显示"待配置 OCR" |

### 数据库初始化

```sql
-- 登录 MySQL
mysql -u root -p

-- 创建数据库和用户
CREATE DATABASE sdu_assistant CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER 'sdu'@'localhost' IDENTIFIED BY 'sdu_dev_2026';
GRANT ALL PRIVILEGES ON sdu_assistant.* TO 'sdu'@'localhost';
FLUSH PRIVILEGES;
```

表结构 + 演示数据由 Flyway 启动时自动迁移（V1 ~ V17），**无需手动执行 SQL**。

### 后端启动

```bash
cd backend

# 1. 复制环境配置
copy .env.example .env
# 编辑 .env，填入：
#   DB_URL / DB_USERNAME / DB_PASSWORD   （数据库连接）
#   AI_API_KEY                             （DeepSeek API Key，不填则 AI 功能降级）
#   JWT_SECRET                             （至少 32 字符的随机串）

# 2. 编译
.\mvnw.cmd -q -DskipTests compile

# 3. 启动（开发模式，热重载）
.\mvnw.cmd spring-boot:run
# 后端启动后监听 http://localhost:8080/api
```

### 前端启动

```bash
cd frontend

# 1. 安装依赖
npm install

# 2. 开发模式（H5）
npm run dev:h5
# 浏览器打开终端输出的地址（默认 http://localhost:5173）

# 3. 生产构建
npm run build:h5
# 产物在 frontend/dist/build/h5
```

### 启动顺序

```
1. MySQL 数据库先启动
2. 后端  → 等待 Flyway 迁移完成（日志出现 "Started SduAssistantApplication"）
3. 前端  → 浏览器打开
4. 登录  → 学生账号 2024000000 / Sdu@2026
```

### 开发账号

| 角色 | 学号/账号 | 密码 | userId |
|---|---|---|---|
| 学生（主要演示账号） | `2024000000` | `Sdu@2026` | 1 |
| 审核员 | `8888000000` | `Sdu@2026` | 2 |
| 管理员 | `9999000000` | `Sdu@2026` | 202 |

> 账号由 Flyway V1 migration 创建。首次启动后如需禁用自动创建，在 `.env` 中设置 `APP_BOOTSTRAP_DEMO_USER=false`。

---

## 📂 项目结构

```
x/
├── backend/                                    # Spring Boot 后端
│   ├── mvnw.cmd                                # Maven Wrapper（Windows）
│   ├── pom.xml                                 # Maven 依赖配置
│   ├── .env.example                            # 环境变量模板
│   ├── src/main/
│   │   ├── java/cn/edu/sdu/assistant/
│   │   │   ├── SduAssistantApplication.java   # 启动类
│   │   │   ├── ai/                             # AI ReAct 模块
│   │   │   │   ├── controller/AiController.java
│   │   │   │   ├── dto/AiChatResult.java       # 含 traces 字段
│   │   │   │   └── service/
│   │   │   │       ├── AiChatClient.java       # DeepSeek 调用 + react() 循环
│   │   │   │       ├── AiChatService.java      # 意图路由 + buildTools()
│   │   │   │       └── AiQueryService.java     # 16 工具 invoke/execute
│   │   │   ├── information/                    # 信息收件箱（赛题 3 核心）
│   │   │   │   ├── controller/                 # InformationController + NotificationController
│   │   │   │   ├── service/
│   │   │   │   │   ├── InformationService.java       # CRUD + 自动标签 + Jaccard 去重
│   │   │   │   │   ├── AiInformationExtractor.java   # AI 字段抽取 + extractTags()
│   │   │   │   │   ├── InformationFetchService.java   # 定时/手动网页抓取
│   │   │   │   │   └── InformationExtractor.java      # 规则抽取（无 AI 时降级）
│   │   │   │   └── entity/                    # CampusInformation / InformationSource / Tag
│   │   │   ├── experiment/                     # 实验中心
│   │   │   ├── academic/                      # 学业概览
│   │   │   ├── assessment/                    # 综测档案
│   │   │   ├── task/                          # 待办任务
│   │   │   ├── calendar/                      # 日历日程
│   │   │   ├── knowledge/                     # 知识库（RAG）
│   │   │   ├── dashboard/                     # 工作台总览
│   │   │   ├── reminder/                      # 提醒
│   │   │   ├── user/                          # 认证 + 管理员
│   │   │   └── common/                        # 通用（异常/鉴权/工具类）
│   │   └── resources/
│   │       ├── application.yml                # 主配置（含 .env 导入）
│   │       └── db/migration/                  # Flyway 迁移
│   │           ├── V1__init_schema.sql
│   │           ├── ...
│   │           └── V17__demo_seed_data.sql    # 演示数据（学业/综测/实验）
│   └── ...
├── frontend/                                   # UniApp + Vue 3 前端
│   ├── package.json
│   ├── vite.config.ts
│   ├── pages/                                  # 页面（含 AI 助手、信息收件、实验、学业、综测）
│   ├── src/
│   │   ├── api/                                # 后端 API 封装
│   │   ├── store/                              # Pinia 状态管理
│   │   ├── components/                        # 通用组件
│   │   └── utils/                              # 工具函数
│   └── ...
└── docs/
    └── ...
```

---

## 📜 完整 API 端点

后端所有接口统一前缀 `/api`，需在请求头携带 `Authorization: Bearer <JWT>`。

### 认证

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/auth/login` | 学号+密码登录，返回 JWT |
| POST | `/auth/logout` | 登出 |

### 信息收件箱（赛题 3）

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/information` | 列表，支持 query/status/category/source/limit |
| GET | `/information/{id}` | 详情 |
| POST | `/information` | 手动录入（AI 自动抽字段+打标签+查重） |
| PUT | `/information/{id}/status` | 更新处理状态 |
| POST | `/information/{id}/tags` | 添加标签 |
| DELETE | `/information/{id}/tags/{name}` | 删除标签 |
| POST | `/information/{id}/convert` | 转待办（target=TODO）或日程（target=CALENDAR） |
| POST | `/information/{id}/fetch` | 重新抓取原文 |
| GET | `/information/stats` | 统计 |
| GET | `/information/sources` | 信息源列表 |
| POST | `/information/sources` | 新增信息源 |
| POST | `/information/sources/{id}/fetch` | 手动触发抓取 |
| GET | `/notifications` | 通知（稍后读） |

### 实验中心

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/experiments/projects` | 项目列表（含任务） |
| POST | `/experiments/projects` | 创建项目 |
| GET | `/experiments/tasks` | 任务列表 |
| POST | `/experiments/tasks` | 创建任务 |
| PUT | `/experiments/tasks/{id}/status` | 更新任务状态 |

### 学业 / 综测 / 待办 / 日历 / 课程

| 模块 | 路径前缀 |
|---|---|
| 学业概览 | `/academic/overview` |
| 综测档案 | `/assessment/overview` |
| 待办 | `/tasks` |
| 日历 | `/calendar/events` |
| 课程 | `/courses` |

### AI 助手

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/ai/chat` | 发送消息（自动路由：写意图→ReAct，只读→RAG） |
| GET | `/ai/tools` | 当前可用的 16 个工具清单 |

---

## 🧪 演示数据

由 Flyway V17 migration 自动灌入（userId=1，即学生账号 `2024000000`）：

| 类型 | 数量 | 内容 |
|---|---|---|
| 成绩记录 grade_record | 18 | 2026-2027-1 共 11 门 + 2025-2026-2 共 7 门，每门含分数 + grade_point |
| 综测档案 assessment_profile | 1 | 2026-2027 学年 |
| 综测记录 assessment_record | 16 | 五大分类（德育/身心/文艺/创新/劳动）真实风格记录 |
| 实验项目 experiment_project | 2 | 网络协议分析实验 + 机器学习基础实验 |
| 实验任务 experiment_task | 6 | 含目标/内容/要求/运行环境 |
| 日历事件 calendar_event | 5 | 课程 + ACM 训练 |
| 待办 todo_task | 3 | 编译原理报告 + 网络抓包 + CCPC 报名 |

---

## 🤖 AI 工具使用声明

> 按赛题提交要求，独立声明本项目开发与运行中使用的 AI 工具、使用环节及人机协作方式。

### 运行时 AI 服务

| AI 工具 | 类型 | 使用环节 | 协作方式 |
|---|---|---|---|
| **DeepSeek deepseek-chat**（api.deepseek.com） | 商用大模型 API | AI 助手 ReAct 执行、RAG 单轮问答、信息字段抽取、自动标签、AI 摘要 | 模型作为 **ReAct 架构中的推理引擎**，负责：① 判断调用哪些工具 ② 组织 tool_calls 参数 ③ 基于工具执行结果生成最终回答。**模型不直接读写数据库**——所有写操作走后端 Service 层的公开方法，业务校验不绕过。 |
| **DeepSeek deepseek-chat**（同上） | 商用大模型 API | AiInformationExtractor.extractTags() 中可选的标签补充 | 当关键词匹配无法满足时，让模型基于全文补 2-3 个领域标签，结果会被去重/截断到 5 个以内。 |
| **Jsoup**（非 AI，但列在这里因为与抓取相关） | Java HTML 解析 | 官网通知抓取后的 DOM 清洗 | 规则工具，与 AI 无关。 |

### 开发时使用的 AI 辅助工具

| AI 工具 | 使用环节 | 人机协作说明 |
|---|---|---|
| **Trae IDE**（字节跳动出品，本会话中使用） | 代码生成、重构、调试、README 撰写 | 核心设计决策（ReAct 架构选型、工具 schema 设计、去重算法选择、状态机定义）由开发者完成。AI 辅助完成样板代码（Controller/DTO/Mapper 等）、Bug 定位（循环依赖/状态值不匹配）、文档撰写。所有生成的代码均经开发者人工审核并手动调整。 |
| **Trae IDE 内置浏览器测试** | 端到端接口回归验证 | AI 编写 PowerShell 脚本调用真实 API，开发者审阅输出确认业务逻辑正确。 |

### 未使用 / 说明

- **Tesseract OCR**：本项目支持图片上传 OCR 识别，但需用户自行在本机安装 Tesseract 并配置路径。本项目**不内置 OCR 引擎**，未配置时明确降级。
- **无 AI 时的降级**：若 `.env` 中未填 `AI_API_KEY`，系统自动降级为规则抽取模式——信息字段用正则/关键词提取，标签只用关键词匹配，AI 助手返回"未配置 AI"提示。**无伪造结果**。

### 核心设计决策（由开发者完成，非 AI 生成）

1. **ReAct 架构选型**：选用 DeepSeek function calling + 自研 6 步循环，而非 LangChain / AutoGen 等框架
2. **16 个工具 schema 定义**：每个工具的 name/description/required 字段由开发者手写，确保模型理解准确
3. **写意图正则路由**：`AiChatService.isWriteIntent()` 的正则表达式由开发者设计并手动调优
4. **相似度去重算法**：选用 Jaccard + 中文 2-gram，阈值 0.7，由开发者确定
5. **状态机定义**：ExperimentTask.status 只接受 TODO/IN_PROGRESS/DONE/BLOCKED，拒绝 COMPLETED 等别名
6. **安全策略**：双重鉴权 + 业务校验不绕过 + 写操作步数上限

---

## 📄 第三方资源来源与许可证声明

| 资源 | 来源 | 许可证 |
|---|---|---|
| Spring Boot 3.5.7 | https://spring.io | Apache License 2.0 |
| MyBatis-Plus 3.5.14 | https://baomidou.com | Apache License 2.0 |
| Flyway | https://flywaydb.org | Apache License 2.0 |
| JJWT 0.12.6 | https://github.com/jwtk/jjwt | Apache License 2.0 |
| jsoup 1.18.3 | https://jsoup.org | MIT License |
| Apache POI 5.4.1 | https://poi.apache.org | Apache License 2.0 |
| Apache PDFBox 3.0.5 | https://pdfbox.apache.org | Apache License 2.0 |
| Lombok 1.18.34 | https://projectlombok.org | MIT License |
| UniApp 3.0.0 | https://uniapp.dcloud.net.cn | Apache License 2.0 |
| Vue 3.5.22 | https://vuejs.org | MIT License |
| Pinia 3.0.3 | https://pinia.vuejs.org | MIT License |
| TypeScript 5.9.3 | https://www.typescriptlang.org | Apache License 2.0 |
| Vite 5.4.20 | https://vitejs.dev | MIT License |
| Tesseract（可选） | https://github.com/tesseract-ocr | Apache License 2.0 |
| DeepSeek API（运行时） | https://api.deepseek.com | 商业 API，按调用量计费 |

### 数据来源

- **软件学院官网通知抓取**（`https://www.sc.sdu.edu.cn/info/1032/`）：公开通知公告，按原文摘取，仅保留纯净正文与元数据。
- **演示数据**：为方便评审，Flyway V17 migration 自动灌入 userId=1 的真实风格数据。**不涉及真实个人隐私数据**，所有学生/教师姓名、学号、成绩均为虚构演示用途。
- **综测规则**：参考山东大学软件学院 2026 年度综合评价文件，具体规则版本在数据库 `assessment_profile.rule_version` 字段中标注（当前：`SDU-SC-ASSESS-2026-V1`）。

### 开源许可

本项目采用 **Apache License 2.0**，见根目录 `LICENSE` 文件。

---

## 🧩 赛题 3 功能闭环验证

以下为真实 API 回归结果（后端 `localhost:8080`，学生账号 `2024000000`）：

| 赛题 3 需求 | 接口/功能 | 验证结果 |
|---|---|---|
| 多源信息捕获 | `POST /api/information` + `POST /api/information/sources/{id}/fetch` | ✅ 官网自动抓取 + 手动粘贴 + 图片上传三种入口 |
| 纯净阅读器 | `GET /api/information/{id}` | ✅ 只返回正文 + 摘要 + 标签 |
| 分类与状态 | 9 类分类枚举 + 6 种状态枚举 | ✅ 完整覆盖 |
| 全文检索 | `GET /api/information?query=关键词` | ✅ 实时过滤 |
| 时间提醒 | deadlineAt → reminder + calendar_event | ✅ 联动生成 |
| AI 摘要 | 入库即生成 summary | ✅ |
| **AI 自动标签** | `AiInformationExtractor.extractTags()` | ✅ 关键词+AI 两层，最多 5 个 |
| **相似度去重** | fingerprint + Jaccard 2-gram > 0.7 | ✅ 真实回归：同标题再录被挡住 |
| **AI ReAct 信息管理** | 4 个信息写工具进 ReAct | ✅ INFORMATION_CREATE / CONVERT / FETCH / ADD_SOURCE |
| 信息转待办/日程 | `POST /api/information/{id}/convert` | ✅ 真实回归：一键转成功 |

---

## 🐛 已知限制

| 限制 | 说明 | 后续改进 |
|---|---|---|
| 没有 AI 时功能降级 | `.env` 未填 `AI_API_KEY` 时，AI 功能全部不可用，只保留规则抽取 | 本地小模型（Ollama） |
| OCR 需自行安装 | Tesseract 不内置，未配置时只保留原始附件 | 增加百度/腾讯云 OCR 作为备选 |
| ReAct 最多 6 步循环 | 防止死循环，但复杂多工具编排可能不够 | 增加 planner-executor 两阶段 |
| 实验任务 deadlineAt 字段 | V17 演示数据里的任务没填截止时间 | Flyway V18 补真实截止时间 |
| 前端 traces 可视化 | 后端返回 traces 数组但前端没渲染 | AI 助手页增加每步工具调用可视化 |
| 无 CI/CD | 未配置 GitHub Actions | 后续加 |

---

## 📞 联系方式

- GitHub: https://github.com/LotusH-coder/sduzhihui
- 赛题：山东大学软件学院 2026 校内赛 · 赛题 3 · 校园"信息碎片"聚合与稍后读工具

---

## 📝 Changelog

- **2026-12-04** · 重写 README，覆盖赛题 3 完整功能、AI ReAct 架构、演示数据说明、AI 使用声明、许可证清单
- **2026-12-03** · 自动标签 + Jaccard 相似度去重 + AI 工具扩至 16 个（新增 INFORMATION_SOURCES 只读 + INFORMATION_CREATE/CONVERT/FETCH/ADD_SOURCE 写操作）
- **2026-12-02** · ReAct 架构上线（DeepSeek function calling + 最多 6 步循环 + 11 工具）+ Flyway V17 演示数据
- **2026-12-01** · 信息收件箱完整闭环 + AI 字段抽取 + 信息转待办/日程
- **2026-11-xx** · 基础框架搭建 + 实验中心/学业/综测/待办/日历模块
