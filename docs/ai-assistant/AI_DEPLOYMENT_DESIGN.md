# AI 助手云服务器部署前置设计

> 项目：药安鉴（Drug Allergy Check）
> 阶段：阶段一「项目分析与 AI 助手总体架构设计」
> 日期：2026-12-03
> 状态：**仅设计，不部署**；服务器配置、操作系统、域名、公网 IP、证书方式均为待确认
> 适用：阶段八实施；当前仓库 `deploy/` 仅有 `.gitkeep`，无任何可执行部署文件

---

## 1. 设计范围与未知项

### 1.1 本设计覆盖

- Linux 云服务器运行环境。
- Docker Compose 服务编排。
- Nginx 反向代理与静态资源。
- HTTPS 证书申请与续期。
- MySQL 数据持久化。
- API Key 与数据库口令的环境变量管理。
- 应用日志、访问日志与轮转。
- 数据库备份与恢复。
- 前后端网络通信与 SSE。
- 开发环境与生产环境隔离。

### 1.2 明确未知（待确认）

| 编号 | 未知项 | 影响 | 本设计处理 |
| --- | --- | --- | --- |
| U1 | 云服务器配置（CPU/内存/磁盘/带宽） | 容器资源限制、MySQL 参数 | 不假设，给出最低建议范围 |
| U2 | 操作系统与版本 | Docker 安装方式、防火墙 | 以 Docker 官方支持的主流 Linux 为准 |
| U3 | 域名与 DNS | HTTPS、CORS、Cookie/回调 | 待确认；配置中使用占位符 |
| U4 | 公网 IP / 安全组 | 访问与防火墙 | 待确认 |
| U5 | 证书方式（Let's Encrypt / 云厂商证书） | Nginx 配置 | 两方案均预留 |
| U6 | 备份保留周期与异地存储 | 成本与合规 | 建议 7 日 + 4 周，待确认 |
| U7 | 是否需要 ICP 备案 / 学校网络限制 | 公网访问 | 待确认 |

---

## 2. 目标部署拓扑

```mermaid
flowchart TB
  User[浏览器 / 手机] -->|HTTPS 443| N[Nginx 容器<br/>TLS 终止 / 静态资源 / 反向代理]
  N -->|/api → backend:8080| B[Backend 容器<br/>Spring Boot 3 / JRE 17]
  B -->|JDBC 3306 内网| M[(MySQL 8.0 容器<br/>数据卷)]
  B -->|HTTPS 出站| L[LLM API<br/>DeepSeek / OpenAI 兼容]
  N -->|静态 dist| S[前端构建产物]
  B --> Logs[应用日志卷]
  N --> NLogs[Nginx 日志卷]
  M --> Backup[备份卷 / 宿主机 / 对象存储]
```

网络分区：

- `edge` 网络：Nginx + Backend，仅 Nginx 暴露 80/443。
- `data` 网络：Backend + MySQL，MySQL 不暴露到宿主机公网。
- 出站：Backend 可访问 LLM API；Nginx 不需要外网出站（证书续期除外）。

---

## 3. Linux 运行环境

| 项 | 建议 | 状态 |
| --- | --- | --- |
| 发行版 | Ubuntu 22.04/24.04 LTS 或同类主流 Linux | 待确认 |
| Docker Engine | 24+ | 待确认 |
| Docker Compose | v2 插件 | 待确认 |
| 时区 | Asia/Shanghai | 建议 |
| 时钟同步 | systemd-timesyncd / chrony | 建议 |
| 防火墙 | 仅开放 22（限制来源）、80、443 | 建议 |
| 非 root 部署用户 | `deploy`，加入 docker 组 | 建议 |
| 目录 | `/opt/yaoanjian/{app,data,backups,logs,nginx}` | 建议 |

最低资源建议（非承诺）：

- 2 vCPU / 4 GB RAM / 40 GB SSD 起步；若 MySQL 与后端同机，建议 4 GB 以上。
- 若启用本地 embedding 模型，需要额外内存/GPU；第一版不启用。

---

## 4. Docker Compose 服务编排

### 4.1 服务清单

| 服务 | 镜像/构建 | 端口 | 卷 | 依赖 | 重启 |
| --- | --- | --- | --- | --- | --- |
| `nginx` | 官方 nginx + 自定义配置 | `80:80`、`443:443` | `nginx_certs`、`nginx_logs`、前端静态产物 | backend healthy | always |
| `backend` | 多阶段构建：Maven → JRE 17 | 内部 `8080` | `app_logs` | mysql healthy | always |
| `mysql` | `mysql:8.0` | 内部 `3306` | `mysql_data`、`mysql_backup` | — | always |
| `certbot`（可选） | certbot/certbot | 无 | `nginx_certs`、`certbot_www` | nginx | 定时任务 |

第一版不引入 Redis、Neo4j、向量库、消息队列。

### 4.2 Compose 结构示意

```yaml
services:
  mysql:
    image: mysql:8.0
    command: --character-set-server=utf8mb4 --collation-server=utf8mb4_0900_ai_ci
    environment:
      MYSQL_DATABASE: allergy_llm
      MYSQL_USER: allergy_app
      MYSQL_PASSWORD: ${DB_PASSWORD}
      MYSQL_ROOT_PASSWORD: ${DB_ROOT_PASSWORD}
    volumes:
      - mysql_data:/var/lib/mysql
      - ./init:/docker-entrypoint-initdb.d:ro
    networks: [data]
    healthcheck:
      test: ["CMD", "mysqladmin", "ping", "-h", "127.0.0.1", "-p${DB_ROOT_PASSWORD}"]
      interval: 10s
      timeout: 5s
      retries: 10
    restart: always

  backend:
    build: ../backend
    environment:
      DB_URL: jdbc:mysql://mysql:3306/allergy_llm?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai
      DB_USERNAME: allergy_app
      DB_PASSWORD: ${DB_PASSWORD}
      JWT_SECRET: ${JWT_SECRET}
      AI_BASE_URL: ${AI_BASE_URL}
      AI_API_KEY: ${AI_API_KEY}
      AI_MODEL: ${AI_MODEL}
      AI_TIMEOUT_MS: ${AI_TIMEOUT_MS:-8000}
    volumes:
      - app_logs:/app/logs
    networks: [edge, data]
    depends_on:
      mysql:
        condition: service_healthy
    restart: always

  nginx:
    image: nginx:1.27-alpine
    ports:
      - "80:80"
      - "443:443"
    volumes:
      - ./nginx/nginx.conf:/etc/nginx/nginx.conf:ro
      - ./nginx/conf.d:/etc/nginx/conf.d:ro
      - nginx_certs:/etc/letsencrypt:ro
      - nginx_logs:/var/log/nginx
      - ../frontend/dist:/usr/share/nginx/html:ro
    networks: [edge]
    depends_on: [backend]
    restart: always

volumes:
  mysql_data:
  mysql_backup:
  app_logs:
  nginx_certs:
  nginx_logs:

networks:
  edge:
  data:
    internal: true
```

> 注意：`frontend/dist` 由构建阶段生成；生产环境不建议把源码目录直接挂载。实际部署时用前端构建镜像或 CI 产物复制到 Nginx 镜像。

### 4.3 健康检查

- 当前后端 **未引入 actuator**，`/actuator/health` 在配置中被放行但实际不可用。
- 阶段八二选一：
  1. 引入 `spring-boot-starter-actuator`，暴露只读 `/actuator/health`；
  2. 提供无需认证的内部探活端点（仅容器网络可访问），或使用 TCP 端口检查。
- MySQL 使用 `mysqladmin ping`。
- Nginx 使用 `wget -q --spider http://127.0.0.1/`。

---

## 5. Nginx 反向代理设计

### 5.1 职责

- HTTP → HTTPS 跳转。
- 提供前端静态文件与 SPA fallback（`try_files $uri /index.html`）。
- `/api/` 反向代理到 `backend:8080`。
- SSE 关闭缓冲、延长读超时。
- 安全响应头、请求体大小限制、访问日志。

### 5.2 关键配置片段

```nginx
server {
    listen 80;
    server_name ${DOMAIN};
    return 301 https://$host$request_uri;
}

server {
    listen 443 ssl http2;
    server_name ${DOMAIN};

    ssl_certificate     /etc/letsencrypt/live/${DOMAIN}/fullchain.pem;
    ssl_certificate_key /etc/letsencrypt/live/${DOMAIN}/privkey.pem;
    ssl_protocols TLSv1.2 TLSv1.3;
    ssl_session_cache shared:SSL:10m;

    add_header X-Frame-Options SAMEORIGIN always;
    add_header X-Content-Type-Options nosniff always;
    add_header Referrer-Policy strict-origin-when-cross-origin always;
    add_header Strict-Transport-Security "max-age=31536000; includeSubDomains" always;

    root /usr/share/nginx/html;
    index index.html;
    client_max_body_size 2m;

    location / {
        try_files $uri $uri/ /index.html;
    }

    location /api/ {
        proxy_pass http://backend:8080;
        proxy_http_version 1.1;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        proxy_read_timeout 120s;
    }

    # SSE：关闭缓冲，避免逐字输出被 Nginx 攒包
    location /api/assistant/sessions/ {
        proxy_pass http://backend:8080;
        proxy_http_version 1.1;
        proxy_set_header Connection "";
        proxy_set_header Host $host;
        proxy_buffering off;
        proxy_cache off;
        proxy_read_timeout 120s;
        add_header X-Accel-Buffering no;
    }
}
```

### 5.3 SSE 注意事项

- 后端响应头 `X-Accel-Buffering: no`。
- 心跳 10–15 秒。
- 代理读超时 ≥ 模型超时 + 30 秒。
- 前端 `fetch` 读取流，不使用 `EventSource`（需要 Authorization 与 POST）。

---

## 6. HTTPS 证书

### 6.1 方案 A：Let's Encrypt + certbot

- 首次：`certbot certonly --webroot -w /var/www/certbot -d ${DOMAIN}`。
- 续期：`certbot renew --webroot -w /var/www/certbot`，cron 每日执行。
- Nginx 挂载证书目录；续期后 reload。
- 需要 80 端口可达，DNS 已解析。

### 6.2 方案 B：云厂商证书

- 在云平台申请/上传证书。
- 将证书挂载到 Nginx，配置路径。
- 适合无法开放 80 或学校网络限制场景。

### 6.3 待确认

- 域名、DNS 解析、备案、证书类型、是否允许 80 端口验证。
- HSTS 建议在 HTTPS 稳定后启用，避免配置错误锁死访问。

---

## 7. MySQL 数据持久化

### 7.1 存储

- 命名卷 `mysql_data` 挂载 `/var/lib/mysql`；不要使用匿名卷。
- 备份卷 `mysql_backup` 或宿主机目录 `/opt/yaoanjian/backups`。
- 数据目录权限仅部署用户可读。

### 7.2 初始化

- 首次启动执行 `docs/design/schema.sql`（20 表）。
- 生产环境**不导入** `sample_data.sql` 测试数据。
- 阶段二新增 AI 表通过迁移脚本执行，禁止手工改表后不记录。

### 7.3 迁移策略

- 版本化 SQL：`deploy/migrations/V001__ai_tables.sql` 等。
- 迁移前自动备份；失败可回滚。
- 迁移脚本幂等或带版本表。

### 7.4 参数建议

- `utf8mb4` / `utf8mb4_0900_ai_ci`。
- `max_connections`、`innodb_buffer_pool_size` 按服务器内存调整（待确认配置）。
- 慢查询日志开启，阈值 1s。

---

## 8. 环境变量与密钥管理

### 8.1 变量清单

| 变量 | 用途 | 是否敏感 | 示例/说明 |
| --- | --- | --- | --- |
| `DB_URL` | JDBC 地址 | 否 | 容器内 `mysql:3306` |
| `DB_USERNAME` | 应用数据库用户 | 否 | `allergy_app` |
| `DB_PASSWORD` | 应用数据库口令 | 是 | 部署时生成 |
| `DB_ROOT_PASSWORD` | MySQL root 口令 | 是 | 仅初始化使用 |
| `JWT_SECRET` | JWT 签名密钥 | 是 | ≥32 字符随机串 |
| `AI_BASE_URL` | 模型接口地址 | 否 | OpenAI 兼容地址 |
| `AI_API_KEY` | 模型密钥 | 是 | 仅服务端 |
| `AI_MODEL` | 模型名 | 否 | 待确认 |
| `AI_TIMEOUT_MS` | 模型超时 | 否 | 8000 |
| `DOMAIN` | 域名 | 否 | 待确认 |

### 8.2 管理要求

- 使用服务器上的 `.env`，权限 `600`，属主为部署用户。
- `.env` 不提交 Git；仓库只提供 `.env.example`（占位符）。
- 生产与开发使用不同 Key、不同数据库、不同 JWT 密钥。
- 密钥轮换：JWT 轮换会使旧令牌失效，需在维护窗口执行。
- **必须移除 `application.yml` 中的 JWT 默认值**，改为缺失即启动失败。
- 不在日志、错误响应、前端代码中输出 Key。

---

## 9. 应用日志与监控

### 9.1 日志分类

| 日志 | 位置 | 内容 | 脱敏 |
| --- | --- | --- | --- |
| 后端应用日志 | `app_logs` / stdout | 请求、异常、AI 调用元数据 | 不记录问题原文、姓名、手机号 |
| Nginx 访问日志 | `nginx_logs` | IP、路径、状态、耗时 | 可截断 IP |
| MySQL 慢查询 | MySQL 日志卷 | SQL 摘要 | 不含健康数据明文 |
| Docker 日志 | `docker logs` | 容器 stdout/stderr | `json-file` 轮转 |

### 9.2 轮转

```yaml
logging:
  driver: json-file
  options:
    max-size: "10m"
    max-file: "3"
```

后端可用 logback 按天/大小轮转，保留 14 天（待确认）。

### 9.3 监控（第一版轻量）

- `docker ps` / healthcheck 状态。
- 磁盘使用率、内存、CPU（`node_exporter` 可选，非第一版必须）。
- AI 调用失败率、平均延迟、token 用量（应用日志统计）。
- 不做完整 Prometheus/Grafana 栈，避免过度设计。

---

## 10. 数据库备份与恢复

### 10.1 备份

```bash
mysqldump -h 127.0.0.1 -u root -p"$DB_ROOT_PASSWORD" \
  --single-transaction --routines --triggers --events \
  allergy_llm | gzip > /opt/yaoanjian/backups/allergy_llm_$(date +%F_%H%M).sql.gz
```

- 每日 02:00 执行；保留 7 日 + 4 周（待确认）。
- 备份文件校验：gzip 完整性、文件大小、随机抽样恢复。
- 异地：对象存储或另一台机器（待确认）。
- 备份目录不与 MySQL 数据卷同一磁盘故障域。

### 10.2 恢复

```bash
gunzip < backup.sql.gz | mysql -h 127.0.0.1 -u root -p"$DB_ROOT_PASSWORD" allergy_llm
```

- 恢复前停止后端写入。
- 恢复后执行一致性检查：表数量、关键计数、登录与筛查冒烟。
- 每阶段至少一次恢复演练并记录。

### 10.3 目标（建议）

- RPO ≤ 24 小时（每日备份）；关键演示前手动备份。
- RTO ≤ 2 小时（单机恢复）。

---

## 11. 前后端网络通信

| 通信 | 路径 | 说明 |
| --- | --- | --- |
| 浏览器 → Nginx | HTTPS 443 | 唯一入口 |
| 浏览器 → API | `/api/**` | Nginx 反代，JWT |
| 浏览器 → SSE | `/api/assistant/sessions/*/messages/stream` | `proxy_buffering off` |
| Nginx → Backend | `backend:8080` | Docker 内部 DNS |
| Backend → MySQL | `mysql:3306` | `data` 内部网络 |
| Backend → LLM | HTTPS 出站 | 仅服务端，Key 注入 |
| Certbot → ACME | HTTP 80 / HTTPS | 续期 |

CORS：

- 生产环境限制为 `https://${DOMAIN}`，不使用 `*`。
- 开发环境允许 `localhost` 任意端口（现状），生产必须收紧。
- SSE 与普通 API 使用同一 Origin 策略。

---

## 12. 开发环境与生产环境隔离

| 维度 | 开发 | 生产 |
| --- | --- | --- |
| 启动 | 本地 Maven + Vite | Docker Compose |
| 数据库 | 本地 MySQL，可导入样例 | 独立 MySQL，仅正式数据 |
| 配置 | `application.yml` + 本地环境变量 | 服务器 `.env` + Compose |
| AI Key | 可选测试 Key | 生产 Key，限额 |
| CORS | localhost 任意端口 | 固定域名 |
| Swagger | 开启 | 关闭或仅内网 |
| 日志 | 控制台 | 文件 + 轮转 |
| 数据 | 测试/脱敏 | 正式/备份 |
| 调试 | 可开 SQL 日志 | 关闭详细 SQL 与堆栈 |

建议：

- 使用 `docker-compose.dev.yml` 与 `docker-compose.prod.yml` 两个覆盖文件。
- 开发库名 `allergy_llm_dev`，生产库名 `allergy_llm`。
- 禁止把生产备份恢复到开发环境后对外访问。

---

## 13. 部署流程（阶段八执行）

```text
1. 服务器初始化：用户、目录、防火墙、Docker
2. 拉取代码 / 构建产物
3. 配置 .env（密钥、域名）
4. 构建镜像：backend、frontend
5. 启动 MySQL → 执行 schema/迁移
6. 启动 backend → 健康检查
7. 启动 Nginx → 配置证书 → reload
8. 冒烟测试：登录、查药、筛查、助手、SSE
9. 配置备份 cron、日志轮转
10. 记录部署版本与回滚点
```

### 13.1 冒烟清单

- [ ] HTTP 自动跳转 HTTPS。
- [ ] 登录 `user/123456`（演示账号按需创建）。
- [ ] 查药 → 候选 → 结果页正常。
- [ ] 助手同步问答正常。
- [ ] 助手 SSE 逐字输出，无缓冲。
- [ ] 规则结果卡与模型文本分离。
- [ ] 未配置 Key 时显示“本地知识库模板”。
- [ ] 404/500 错误不泄露堆栈。
- [ ] 数据库重启后数据仍在。
- [ ] 备份文件可生成、可恢复（演练环境）。
- [ ] 移动端 390px 无横向溢出。

### 13.2 回滚

- 保留上一版本镜像 tag。
- 数据库迁移采用向后兼容策略；破坏性变更必须先备份。
- 回滚步骤：停止 backend → 切回上一镜像 → 如需回滚数据库 → 启动 → 冒烟。

---

## 14. 安全加固清单

- [ ] 移除 JWT 默认密钥，缺失即失败。
- [ ] 数据库不暴露公网，仅内网。
- [ ] 仅 80/443 对外，SSH 限制来源。
- [ ] `.env` 权限 600，不入库。
- [ ] 生产关闭 Swagger 或加内网限制。
- [ ] CORS 固定域名。
- [ ] 登录与助手接口限流。
- [ ] AI Key 仅服务端，日志不打印。
- [ ] 上传/请求体限制 2MB。
- [ ] 错误响应不返回堆栈与 SQL。
- [ ] 备份文件加密/权限保护（待确认）。
- [ ] 过敏史外发策略通过评审。

---

## 15. 待确认与下一步

1. 用户提供服务器配置、操作系统、域名、公网 IP、证书方式。
2. 确认备份保留周期与异地存储。
3. 确认是否需要备案、学校网络是否限制 80/443。
4. 确认生产环境 AI Key 与配额。
5. 阶段八开始前，先完成本地 Docker Compose 演练与恢复演练。

**本阶段不执行任何远程部署操作。**
