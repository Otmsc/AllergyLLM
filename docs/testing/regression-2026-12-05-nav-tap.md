# 回归记录：服务器错误排查 + 导航点击震动移除（2026-12-05）

对应记录：DEVELOPMENT_LOG DEC-040、BUG_TRACKER BUG-042。纯前端 CSS 改动，后端版本保持 **0.10.3** 不变。

## 1. 服务器错误排查（结论：当前后端健康，无需代码修复）

- 现象：用户用 IDE 运行后端后访问网站报「服务器错误」。
- 取证：当前 IDE 后端进程 PID 1708，2026-12-05 13:31 启动（JDK ms-21.0.12.1，classpath `target\classes`），监听 8080；前端 Vite dev server（node PID 40072，13:27 启动）监听 **5173**（`vite.config.js` 默认端口），`/api` 代理指向 `127.0.0.1:8080` 实测连通。文档中的 5199 为过期实例信息，已同步修正 CURRENT_CONTEXT。
- 全量真实接口验证（约 28 项，全部 HTTP 200 / 业务码正常）：
  - 认证与档案：user/123456 与 admin/123456 登录、`users/me`、`profiles/7` 及 allergies/medications/reactions 子资源。
  - 药品与知识库：drugs 搜索/registry/详情、allergens、`knowledge/drugs`、`rag/status`。
  - 筛查与建议：screenings 列表 + 新建（screeningId=24，MATCHED/HIGH，规则引擎输出）、advice 生成（adviceId=7，SUCCESS）。
  - AI 助手：`assistant/status`、`ai/status`、conversations（total=91）与会话 375/378/384/385 消息回读、`agent/tools`、`agent/audit`、agent/chat 三例（成分问题→KNOWLEDGE_BASE；「常见过敏原」→LLM_GENERAL 且正文无内部前缀，确认运行的是 0.10.3；「阿莫西林我能吃吗」+profileId=7→riskResult HIGH）、SSE stream（话题门禁拒答，meta/delta/done 完整）。
  - 管理端：admin/stats、users、drugs、agent-audit。
- 数据库核对：当日新增记录仅为本轮测试数据且全部 SUCCESS，无失败调用。
- 根因判断：报错来自 13:31 重启之前的旧 IDE 进程——2026-12-04 Maven 重建 0.10.3 后，旧 JVM 内类文件过期/混载导致运行时异常；用户当日重启 IDE 后端后已加载 0.10.3，问题消失。本轮未修改任何后端代码。
- 正确访问地址：`http://localhost:5173`（用户端）、`http://localhost:5173/admin/overview`（管理端）。

## 2. BUG-042：导航点击震动（P3，已修复）

- 复现步骤：桌面端点击顶部导航任一链接（或管理端侧栏链接），按住瞬间链接左右抖动约 ±1.5px。
- 根因：`frontend/src/styles/ledger.css` 中 `@keyframes nav-tap`（translateX ±1.5px 往复）挂在 `.nav__link:active, .admin-nav__link:active`，点击按压态触发抖动动画。
- 修复：删除整个 `nav-tap` keyframes 块；`:active` 规则改为 `opacity: 0.72;`，保留轻按视觉反馈但不再位移。全仓 `rg` 复核无 `nav-tap` 残留引用；移动端底部 tabbar 本无抖动动画；代码中无 `navigator.vibrate` 调用。
- 回归（真实执行）：`npm test` vitest **32/32 通过**；`npm run build` 通过（2323 modules，30.71s，仅既有大包体积提示）。5173 dev server HMR 自动生效，无需重启。

## 3. 已知限制

- 「服务器错误」根因为旧进程状态推断 + 当前全量接口健康佐证，旧进程报错瞬间的堆栈未捕获（进程已被用户重启替换），如再次出现需第一时间保留 IDE 控制台日志。
- 本轮未做浏览器像素级按压态截图比对，按压反馈以 CSS 规则审查 + 构建产物为准。
