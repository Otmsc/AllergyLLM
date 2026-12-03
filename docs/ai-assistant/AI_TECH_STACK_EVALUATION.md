# AI 助手技术选型评估

> 项目：药安鉴（Drug Allergy Check）
> 阶段：阶段一「项目分析与 AI 助手总体架构设计」
> 日期：2026-12-03
> 状态：设计评估，待人工审核；不代表已引入任何新依赖
> 评估原则：**不为追求技术数量引入新框架**；优先复用现有 Spring Boot + MySQL 能力

---

## 1. 评估结论总表

| # | 技术项 | 第一版建议 | 首选方案 | 暂不采用 | 主要理由 |
| --- | --- | --- | --- | --- | --- |
| 1 | Spring AI vs 自定义 DeepSeek 封装 | **自定义封装** | 现有 OpenAI 兼容客户端 + 统一 `LlmClient` 接口 | Spring AI | 当前 Boot 3.2.5 与 Spring AI 版本兼容需额外验证；现有客户端已可用；避免大依赖 |
| 2 | BM25 检索 | **MySQL FULLTEXT 起步** | InnoDB FULLTEXT + ngram，字段加权 | Lucene / Elasticsearch | 零新增服务；若验收严格要求 BM25，再换 Lucene |
| 3 | 向量模型与向量存储 | **第一版不引入** | 词法 + 图谱检索 | Qdrant / Milvus / pgvector | 当前语料规模小；向量库增加运维与成本；先用评测验证召回 |
| 4 | MySQL 关系图 vs Neo4j | **MySQL 逻辑图** | 现有 20 表 + 多表连接 + 视图 | Neo4j | 数据量小、查询固定 2–3 跳；避免双写与运维 |
| 5 | Agent 工具调用 | **受限单 Agent** | 自定义 `ToolRegistry` + 模型 function calling（不支持时确定性路由） | Spring AI @Tool / 多 Agent | 可控、可审计；避免自主循环与越权 |
| 6 | 会话上下文存储 | **MySQL** | `ai_chat_session` / `ai_chat_message` | Redis / 浏览器 sessionStorage 作为主存储 | 需跨设备与审计；Redis 非第一版必需 |
| 7 | SSE 流式响应 | **采用** | Spring MVC `SseEmitter` + fetch 流式读取 | WebSocket | 单向推送足够；现有 MVC 无需 WebFlux |
| 8 | Docker 云部署 | **采用** | Docker Compose + Nginx + MySQL + 后端容器 | Kubernetes / 多节点编排 | 单机课程项目足够；K8s 过重 |

---

## 2. Spring AI 与自定义 DeepSeek API 封装

### 2.1 引入目的

为大模型调用提供统一抽象：模型切换、提示词、工具调用、流式输出、可观测性。

### 2.2 方案对比

| 维度 | 方案 A：自定义封装（现有路线） | 方案 B：Spring AI |
| --- | --- | --- |
| 实现方式 | 现有 `AssistantLlmClient` / `OpenAiCompatibleProvider` 直接调用 `/chat/completions` | 引入 Spring AI starter，使用 ChatClient、Advisor、ToolCallback |
| 优点 | 依赖少；完全可控；已和现有配置、超时、降级、日志贴合；便于按项目规则做输出校验 | 统一抽象；工具调用与 RAG 组件齐全；后续扩展快 |
| 缺点 | 需要自己实现流式、工具调用、重试、观测；不同厂商差异需自行适配 | 版本与 Spring Boot 3.2.5 的兼容性需验证；学习成本高；抽象层可能隐藏细节，排错复杂；依赖体积增加 |
| 学习/维护成本 | 低—中（团队已熟悉现有代码） | 中—高（需学习 ChatClient、Advisor、ToolCallback、VectorStore 等） |
| 与现有项目兼容性 | 高：`app.ai.*` 配置、模板降级、`ai_advice_record` 可直接复用 | 中：需升级/对齐 Boot 版本或锁定兼容版本；现有自定义客户端需迁移 |
| 第一版建议 | **采用** | 暂不采用；阶段四/五再评估 |

### 2.3 DeepSeek 接入方式

- DeepSeek 提供 OpenAI 兼容的 chat completions 接口，可复用现有 `base-url + api-key + model` 配置。
- 只要求服务端持有 Key；前端不接触。
- 模型名、上下文长度、是否支持 function calling、价格与限流：**待确认**，以供应商当前文档为准。
- 抽象接口建议：

```java
public interface LlmClient {
    boolean available();
    String model();
    LlmResult complete(LlmRequest request);          // 同步
    void stream(LlmRequest request, TokenConsumer consumer); // 流式
}
```

### 2.4 结论

第一版保留自定义封装，补齐统一接口、流式与工具调用协议；不在阶段二—三引入 Spring AI。只有当出现“多模型供应商频繁切换”或“需要现成 VectorStore/Advisor 生态”时再评估迁移。

---

## 3. BM25 检索实现方案

### 3.1 引入目的

在结构化图谱之外，对说明书、注意事项、过敏原解释等长文本做相关性召回，弥补“只知道药名、不知道该查哪条规则”的问题。

### 3.2 方案对比

| 方案 | 优点 | 缺点 | 学习/维护 | 兼容性 | 建议 |
| --- | --- | --- | --- | --- | --- |
| MySQL InnoDB FULLTEXT + ngram | 零新增服务；与现有 MySQL 同库；事务一致；部署简单 | 相关度算法不是严格 BM25；中文分词依赖 ngram；复杂排序能力弱 | 低 | 高 | **第一版采用（词法召回）** |
| Apache Lucene（进程内） | 真正的 BM25Similarity；可自定义分词、字段加权、同义词 | 需维护索引文件与重建；增加依赖；多实例需处理索引一致性 | 中 | 中—高（Java 同栈） | 阶段三评测后按需引入 |
| Elasticsearch / OpenSearch | 成熟 BM25、分词、聚合、横向扩展 | 独立服务、内存与运维成本高；与 MySQL 双写一致性问题 | 高 | 中 | 不采用 |
| 纯 SQL `LIKE` | 最简单 | 无相关性排序；性能差；无法处理长文本 | 低 | 高 | 仅用于实体精确匹配，不作为 RAG 检索 |

### 3.3 第一版实现要点

- 新建 `ai_knowledge_chunk`，对 `title`、`chunk_text` 建 FULLTEXT 索引，使用 `WITH PARSER ngram`。
- 查询时对药品名、过敏原名、标题做字段加权；先过滤 `chunk_status=1`、药品/过敏原有效、来源可用。
- 与结构化召回用 RRF 融合；结构化结果优先。
- 明确文档口径：**MySQL FULLTEXT 是词法召回，不宣称严格 BM25**。若课程验收要求 BM25，阶段三引入 Lucene 并保留同一 `LexicalRetriever` 接口。

### 3.4 结论

第一版采用 MySQL FULLTEXT；Lucene 作为“评测不达标时的增强”，不预先引入 Elasticsearch。

---

## 4. 向量模型与向量存储方案

### 4.1 引入目的

解决同义表达、口语化提问、长尾描述与词法不重合的问题，提高召回率。

### 4.2 方案对比

| 方案 | 优点 | 缺点 | 学习/维护 | 兼容性 | 建议 |
| --- | --- | --- | --- | --- | --- |
| 不引入向量检索 | 零成本；可解释；无外部依赖 | 对同义改写召回弱 | 低 | 高 | **第一版采用** |
| 调用 embedding API + Qdrant | 召回强；Qdrant 轻量、Docker 部署简单 | 增加容器、备份、网络与费用；嵌入模型外发文本 | 中—高 | 中 | 阶段三评测后可选 |
| 本地 BGE-M3 + Qdrant/Milvus | 数据不出内网；中文效果好 | 需要 GPU/CPU 资源与模型运维；镜像体积大 | 高 | 中 | 课程项目不建议第一版 |
| MySQL 存 JSON 向量 + 全表扫描 | 不新增服务 | 无索引、性能不可接受；MySQL 8 无原生向量类型 | 低 | 低 | 不采用 |
| pgvector | PostgreSQL 生态成熟 | 与现有 MySQL 技术栈不一致，需迁移 | 高 | 低 | 不采用 |

### 4.3 建议

- 第一版不做向量召回；先把“实体链接 + 图谱 + 词法”做到可评测。
- 触发条件（满足任一再评估）：
  1. 金标问题集召回率低于目标（建议 ≥85%）；
  2. 同义改写问题占比高且词法明显失败；
  3. 语料规模增长到数万块以上。
- 若引入，优先 Qdrant 单容器 + 供应商 embedding API；必须评估说明书文本外发的许可与隐私。

---

## 5. MySQL 关系表知识图谱与 Neo4j

### 5.1 引入目的

组织药品、成分、过敏原、规则与来源之间的关系，支持多跳证据查询。

### 5.2 方案对比

| 维度 | MySQL 逻辑图（现有表） | Neo4j |
| --- | --- | --- |
| 数据模型 | 现有 20 表 + 关联表；图语义由服务层表达 | 原生节点/关系/属性图 |
| 优点 | 零迁移；事务一致；备份/权限/运维沿用现有；SQL 可审计 | 多跳查询表达自然；图算法与可视化强 |
| 缺点 | 复杂多跳 SQL 可读性一般；无图算法 | 新服务、备份、监控、权限；与 MySQL 双写/CDC 一致性；学习成本 |
| 学习/维护成本 | 低 | 中—高 |
| 当前规模适配 | 139 药品 / 203 成分 / 122 过敏原 / 70 规则，完全足够 | 能力过剩 |
| 第一版建议 | **采用** | 不采用 |

### 5.3 何时考虑 Neo4j

- 节点/边规模达到 10^4–10^5 且多跳可变长度查询成为瓶颈；
- 需要路径分析、社区发现、图算法；
- 有独立图数据团队与同步管道。
当前项目不满足，且课程周期有限，迁移收益低于成本。

---

## 6. Agent 工具调用实现方案

### 6.1 引入目的

让助手能根据问题选择“查药品、查规则、做只读筛查、查说明书”等能力，而不是固定串一条流程。

### 6.2 方案对比

| 方案 | 优点 | 缺点 | 风险 | 建议 |
| --- | --- | --- | --- | --- |
| 自定义 `ToolRegistry` + 模型 function calling | 完全可控；工具白名单；易审计；与现有服务贴合 | 需自己实现 schema、参数校验、循环控制 | 中（需防提示注入） | **第一版采用** |
| 确定性意图路由（规则/关键词） | 最稳定、可测试、零模型依赖 | 覆盖有限；口语化差 | 低 | 作为兜底与无模型模式 |
| Spring AI `@Tool` | 开发快；生态完整 | 版本兼容与学习成本；抽象较深 | 中 | 阶段四再评估 |
| 多 Agent（规划/执行/审核） | 分工清晰 | 复杂度、成本、延迟、调试难度高 | 高 | 不采用 |
| 自由 ReAct 循环 | 灵活 | 不可控、易越权、成本高 | 高 | 不采用 |

### 6.3 第一版约束

- 单 Agent，最多 3 次工具调用，最多 1 次模型重试。
- 工具白名单固定；禁止自由 SQL、任意 URL、文件读写、写业务表。
- 工具参数服务端校验；权限在工具内部校验，不依赖模型。
- 模型不支持 function calling 时，用确定性路由完成常见意图。

---

## 7. 会话上下文存储方案

**引入目的**：让多轮对话可恢复、可审计、可删除，并避免把完整历史与健康信息反复发送给模型。

### 7.1 方案对比

| 方案 | 优点 | 缺点 | 适用 |
| --- | --- | --- | --- |
| 浏览器 `sessionStorage`（现状） | 零后端成本；刷新不丢 | 不跨设备；不可审计；用户可篡改；不能作为事实来源 | 仅 UI 缓存 |
| MySQL 新表 | 持久、可审计、跨设备；与现有备份体系一致 | 需建表与清理策略；查询压力小 | **第一版采用** |
| Redis | 读写快、TTL 方便 | 新服务；持久化与备份需配置；课程项目收益低 | 后续限流/缓存 |
| 浏览器 `localStorage` | 简单 | 隐私与跨设备问题更明显 | 不采用 |

### 7.2 建议

- 阶段五新增 `ai_chat_session`、`ai_chat_message`、`ai_tool_call_log`。
- 会话默认保留 30 天（待确认）；提供删除。
- 不把完整历史发送给模型；最近 6 条 + 服务端摘要。
- Redis 仅在需要分布式限流或热点缓存时再引入。

---

## 8. SSE 流式响应方案

**引入目的**：降低用户等待感，让长回答逐段出现；同时保持单向推送、无需双向长连接。

### 8.1 方案对比

| 方案 | 优点 | 缺点 | 兼容性 | 建议 |
| --- | --- | --- | --- | --- |
| Spring MVC `SseEmitter` | 现有 MVC 直接支持；实现简单；单向推送足够 | 需处理超时、断线、线程池；Nginx 需关闭缓冲 | 高 | **第一版采用** |
| `StreamingResponseBody` | 简单流式 | 事件格式需自己封装；错误处理弱 | 高 | 备选 |
| WebSocket | 双向、实时 | 连接管理复杂；本项目不需要双向 | 中 | 不采用 |
| 轮询 | 实现最简单 | 延迟高、请求多、体验差 | 高 | 不采用 |

### 8.2 实施要点

- 端点：`POST /api/assistant/sessions/{id}/messages/stream`，返回 `text/event-stream`。
- 前端用 `fetch` + `ReadableStream`（因为 EventSource 不支持自定义 Header 与 POST）。
- 事件：`meta`、`tool`、`evidence`、`delta`、`done`、`error`。
- Nginx：`proxy_buffering off; proxy_read_timeout 120s; proxy_http_version 1.1;`，后端响应头 `X-Accel-Buffering: no`。
- 心跳：每 10–15 秒发送注释行，防止代理断开。
- 超时/断线：保留已生成内容；提供“重试”与“非流式降级”。

---

## 9. Docker 云部署架构

**引入目的**：把前端、后端、数据库与 Nginx 的依赖固化，确保本地与云服务器一致、可回滚、可备份。

### 9.1 方案对比

| 方案 | 优点 | 缺点 | 适用 |
| --- | --- | --- | --- |
| Docker Compose 单机 | 简单、可复现、成本低；适合课程演示 | 单点故障；扩容需手动 | **第一版采用** |
| 传统手工部署 | 无容器学习成本 | 环境不一致、回滚困难 | 不采用 |
| Kubernetes | 弹性、生态 | 学习与运维成本极高；课程项目过度设计 | 不采用 |
| 云托管 PaaS | 运维少 | 费用、平台锁定、数据库迁移限制 | 待确认 |

### 9.2 建议

- 服务：`nginx`、`backend`、`mysql`；HTTPS 用宿主机证书或 certbot 容器。
- 只暴露 80/443；后端 8080 与 MySQL 3306 仅内部网络。
- 数据卷：`mysql_data`、`mysql_backup`、`nginx_certs`、`app_logs`。
- 环境变量：`DB_PASSWORD`、`JWT_SECRET`、`AI_API_KEY`、`AI_BASE_URL`、`AI_MODEL`。
- 服务器配置、OS 版本、域名、公网 IP：**待确认**，不在本阶段假设。

详细设计见 `AI_DEPLOYMENT_DESIGN.md`。

---

## 10. 明确不引入的技术清单

| 技术 | 不引入原因 | 重新评估触发条件 |
| --- | --- | --- |
| Neo4j | 规模小、查询固定；双写与运维成本高 | 图规模 >10^4 节点/边、需要图算法 |
| 向量数据库（Qdrant/Milvus） | 词法+图谱未评测；增加服务与费用 | 金标召回率不达标、同义问题多 |
| Elasticsearch | 独立服务过重 | 全文检索规模与复杂排序需求显著增长 |
| Redis | 会话可落 MySQL；无限流/缓存刚需 | 多实例限流、热点缓存 |
| Spring AI | 版本兼容与学习成本；现有客户端可用 | 多模型/多向量库频繁切换 |
| WebSocket | 单向流式足够 | 需要双向实时协作 |
| 多 Agent / 自主 ReAct | 安全、成本、调试不可控 | 复杂任务编排且通过安全评审 |
| Kubernetes | 单机课程项目过度设计 | 多节点、高可用、弹性需求 |

---

## 11. 选型风险与验证方式

| 选型 | 主要风险 | 验证方式 | 失败后的退路 |
| --- | --- | --- | --- |
| 自定义 LLM 封装 | 流式/工具调用实现复杂 | 用固定 20 条问题做同步/流式对比 | 保留同步 JSON，暂不上流式 |
| MySQL FULLTEXT | 中文召回不稳定 | 金标问题集 Recall@k | 引入 Lucene BM25 |
| 受限 Agent | 意图覆盖不足 | 意图分类准确率与工具调用正确率 | 增加确定性路由 |
| MySQL 会话 | 数据增长与隐私 | 容量估算 + 删除演练 | 增加归档表/Redis 缓存 |
| SSE | 代理缓冲/断线 | 本地 + Nginx 压测 | 降级为同步 JSON |
| Docker Compose | 单点故障 | 备份恢复与重启演练 | 保留手工部署脚本 |

---

## 12. 参考

- `AI_ASSISTANT_ARCHITECTURE.md`
- `AI_MODULE_DEPENDENCIES.md`
- `AI_DEVELOPMENT_PLAN.md`
- `AI_DEPLOYMENT_DESIGN.md`
- 现有依赖：`backend/pom.xml`、`frontend/package.json`
