# 基于大模型与过敏原知识库的药物过敏风险智能筛查与安全用药平台

大学计算机本科生软件工程课程设计。面向具有明确药物过敏史的个人及其家属，提供个人过敏档案管理、药品信息查询、药品成分匹配、过敏风险筛查与 AI 辅助解释。

## 核心原则

- 风险判定由**规则引擎**完成，大模型只负责辅助解释与信息整理，不参与风险等级判定。
- 筛查结果必须可追溯到具体药品成分、过敏原规则与知识来源。
- 未命中已知规则不等于安全；数据缺失需明确提示。

## 技术栈

| 分类 | 技术 |
| --- | --- |
| 前端 | Vue 3 + Vite + Element Plus |
| 后端 | Java 17 + Spring Boot 3 |
| 持久层 | MyBatis-Plus |
| 数据库 | MySQL 8.0（utf8mb4） |
| 接口 | RESTful API + Swagger/OpenAPI |
| 部署 | Docker（本地演示）+ 云服务器（正式） |

## 目录结构

```text
.
├── backend/                  # Spring Boot 后端（阶段 2 起）
├── frontend/                 # Vue 3 前端（阶段 4 起）
├── deploy/                   # 部署脚本与配置（阶段 8）
├── docs/
│   ├── design/               # 数据库、接口契约、原型、设计规范
│   └── project-management/   # 项目管理文档（概览/进度/日志/上下文/计划）
├── 选题.txt
├── 个人竞品分析与功能需求报告.pdf
├── 可行性分析报告.pdf
├── 数据库设计说明书.pdf
└── ai助手小医仙人物形象.png
```

## 快速开始

数据库脚本位于 `docs/design/`：

```bash
mysql -u root -p < docs/design/schema.sql
mysql -u root -p allergy_llm < docs/design/sample_data.sql
```

后端（阶段 2 已可启动，Java 17 + Maven）：

```bash
cd backend
# 必填环境变量：DB_PASSWORD、JWT_SECRET（至少 32 字符）
mvn clean package
java -jar target/allergy-platform-0.2.0.jar
```

启动后接口文档：`http://localhost:8080/swagger-ui.html`；健康检查：`GET /api/users/me` 返回 401 表示服务正常。

已实现接口：注册、登录、当前用户、档案 CRUD、过敏记录 CRUD、过敏原列表。

前端启动方式将在阶段 4 完成后补充。

## 文档入口

- 项目总体认知：[PROJECT_OVERVIEW.md](docs/project-management/PROJECT_OVERVIEW.md)
- 进度与验收：[PROJECT_PROGRESS.md](docs/project-management/PROJECT_PROGRESS.md)
- 问题与决策记录：[DEVELOPMENT_LOG.md](docs/project-management/DEVELOPMENT_LOG.md)
- 当前断点与交接：[CURRENT_CONTEXT.md](docs/project-management/CURRENT_CONTEXT.md)
- 分阶段计划：[DEVELOPMENT_PLAN.md](docs/project-management/DEVELOPMENT_PLAN.md)

## 安全约定

- 仓库不保存任何密码、Token、API Key；本机 Git 凭证由 Windows 凭据管理器加密保存。
- `.env`、证书、日志、构建产物均不提交。
- 大模型请求只发送必要的筛查结果字段，不发送姓名、手机号等身份信息。
