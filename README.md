# 山大个人信息助手（SDU Personal Assistant）

面向山东大学学生的个人信息管理平台。当前仓库已完成统一工程框架，并实现课程与实验中心第一条业务闭环：JWT 登录、用户隔离、课程/实验任务/依赖/成果管理、Excel/PDF/图片上传识别，以及课程、实验课、实验计划和实验截止时间的统一周视图。

> 当前状态：基础框架 + 统一课表/实验视图 v0.2。培养方案、GPA 与综测规则尚未接入真实规则，不参与正式计算；上传解析结果必须经用户确认后才写入正式课表。

## 目录

```text
frontend/        UniApp + Vue 3 + TypeScript
backend/         Spring Boot + MyBatis-Plus
database/        MySQL 初始化脚本
docs/            API、架构与三人分工
docker-compose.yml
```

## 环境要求

- Node.js 20+
- Java 21
- Maven 3.9+（项目已附 Maven Wrapper，无需全局安装）
- MySQL 8，或 Docker Desktop

## 快速启动

1. 启动数据库：可执行 `docker compose up -d mysql`；本机 MySQL 8 只需先创建 `sdu_assistant` 数据库和 `sdu` 账号，表结构由后端启动时的 Flyway 迁移自动创建
2. 后端：将 `backend/.env.example` 复制为 `backend/.env` 并按本机情况修改，后端会自动加载该文件；然后在 `backend` 执行 `./mvnw spring-boot:run`（Windows 使用 `.\\mvnw.cmd spring-boot:run`）
3. 前端：在 `frontend` 执行 `npm install`、`npm run dev:h5`
4. 浏览器打开终端输出的地址；开发账号 `2024000000`，密码 `Sdu@2026`

后端会首次启动时创建开发账号。生产环境必须设置 `APP_BOOTSTRAP_DEMO_USER=false` 并接入正式用户体系。

课程实验使用流程：登录 → 上传课表/实验安排 → 核对识别记录 → 逐条确认 → 在统一周视图查看课程、实验课、个人实验计划和实验截止时间。个人计划与官方截止时间分别保存；只有经过人工确认的官方截止时间才会自动写入待办和日历。

图片上传始终可用。图片文字识别使用本机 Tesseract，可在 `backend/.env.example` 配置 `TESSERACT_COMMAND` 与 `TESSERACT_LANGUAGE`；未配置时系统会明确显示“已上传、待配置 OCR”，不会伪造识别结果。

详细说明见 [架构说明](docs/ARCHITECTURE.md)、[API 文档](docs/API.md) 与 [协作分工](docs/TEAM_TASKS.md)。

