# 测试说明

## 1. 测试分层

| 层级 | 范围 | 技术 | 数量 |
| --- | --- | --- | --- |
| 后端单元测试 | 服务层、规则引擎、检索、鉴权、Agent 编排、异常处理 | JUnit 5 + Mockito | 454 项 / 64 个测试类 |
| 前端单元测试 | 组件交互、API 封装、工具函数、视图逻辑 | Vitest + Vue Test Utils | 138 项 / 22 个文件 |
| 端到端测试 | 登录注册、同意、查药筛查、档案、用药记录、AI 助手、管理端 | Playwright | 11 个 spec |
| 集成冒烟 | 真实后端 + 真实 MySQL 的跨模块业务流程 | Node 脚本 | `scripts/ci_integration.mjs` |

后端单元测试不依赖数据库与外部服务（全部使用 Mock），可在任意环境直接运行。

## 2. 运行方式

### 后端

```bash
cd backend
mvn test
```

### 前端

```bash
cd frontend
npm run test          # Vitest 单元测试
npm run test:e2e      # Playwright 端到端
```

端到端测试需要可用的后端与数据库：

- 设置 `E2E_API_TARGET` 指向后端地址（默认 `http://127.0.0.1:8080`）；
- 准备测试账号：注册 `user` 与 `admin` 两个账号，并将 `admin` 的 `role_code` 设为 `ADMIN`；
- Playwright 配置中复用本机 Chrome 或使用 Playwright 自带浏览器。

### 集成冒烟

```bash
node scripts/ci_integration.mjs --base http://127.0.0.1:8080
```

覆盖流程：注册、未同意写操作被拒（40302）、同意后建档与过敏记录、筛查结果、家属邀请一次性与撤销重放、AI 确认语义、撤回同意后写拒绝、数据导出、账号注销、接口限流（42901）。

## 3. 持续集成

工作流定义在 `.github/workflows/ci.yml`，推送到 `main` 与 Pull Request 时触发三个任务：

1. **backend**：Temurin JDK 17，`mvn -B -q test`。
2. **frontend**：Node 20，`npm ci` → `npm run test` → `npm run build`。
3. **integration**：启动 MySQL 8.0 服务容器，依次执行基线建表、全部迁移、导入种子数据，打包并启动后端，注册测试账号，运行 Playwright 端到端测试与集成冒烟脚本；失败时输出后端日志。

## 4. 测试关注点

- **医疗安全**：规则引擎只使用已审核规则；零命中返回 `NO_KNOWN_MATCH`；证据链快照完整；症状分析中紧急关键词优先提示就医且不调用模型。
- **权限与同意**：档案所有者 / 可编辑 / 只读三类权限；未同意写操作返回 40302；家属邀请原子消费、防复用、可撤销、带有效期。
- **AI 可靠性**：工具调用超时与轮次上限；写操作整句确认、草稿过期、并发防重；模型输出过滤与思考过程剥离。
- **隐私**：外发模型字段最小化；导出与注销流程；令牌仅存哈希。
- **前端**：关键视图的状态切换（识药结果保留与历史、追问卡片互斥选项、提醒开关）、错误提示与降级展示。
