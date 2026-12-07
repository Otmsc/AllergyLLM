# 回归测试记录：登录 401 静默无提示修复（DEC-055 / BUG-053）

日期：2026-12-07
范围：纯前端（http 拦截器 + 两个视图补 catch），后端保持 **0.10.5** 零改动。

## 1. 问题与复现

- **用户报告**：公网登录页点击登录无反应；DevTools 截图实证 `POST http://101.37.241.65/yaoanjian/api/auth/login` 返回 **401 Unauthorized**（响应体为后端 JSON）。
- **复现步骤**：打开公网登录页 → 输入错误密码（或生产库不存在的账号）→ 勾选协议 → 点击登录 → Network 面板出现 401，但页面**无任何弹窗、无跳转、按钮复位**，表现为「点了没反应」。
- **后端取证（公网实测）**：错误凭据 `POST /api/auth/login` → `401 {"code":40101,"message":"用户名或密码错误"}`，行为正确（AuthService 对「账号不存在」与「密码错误」统一同一文案，不泄露账号存在性）。
- **根因**：`frontend/src/api/http.js` 响应拦截器把**所有 401** 统一按「会话过期」处理：`clearAuth()` 后仅当不在登录页时跳转；**在登录页时跳转被跳过，且该分支不弹任何错误提示**。错误凭据登录恰好命中此路径。这正是 DEC-054 未能复现的「点击登录没反应」的真正根因——上轮巡检使用正确凭据，从未触发 401 分支。
- **次要问题（同轮实测发现）**：`LoginView.submit` 与 `ProfileView.reload` 均为 try/finally 无 catch，401 拒绝向上传播为未处理 Promise 拒绝（浏览器 pageerror/控制台报错；会话过期场景在 /profile 实测命中 1 次 AxiosError pageerror，跳转行为本身正确）。

## 2. 修复内容

| 文件 | 改动 |
| --- | --- |
| `frontend/src/api/http.js` | 401 分流：请求 URL 含 `/auth/login` 的 401 → `ElMessage.error(后端 message || '用户名或密码错误')`，不清登录态不跳转；其余 401 保持「清登录态 + 跳转登录页」。跳转实现抽成可注入 `navigation` 对象（pathname/redirect），供 jsdom 单测注入 |
| `frontend/src/api/http.test.js` | 新增 4 测试：登录 401 弹后端文案且不跳转、登录 401 无文案走兜底、业务 401 清态跳转、业务 401 已在登录页不重复跳转 |
| `frontend/src/views/LoginView.vue` | submit 补 catch（提示由拦截器统一弹出，消除未处理拒绝） |
| `frontend/src/views/ProfileView.vue` | reload 补 catch（同上，会话过期跳转瞬间不再抛 pageerror） |

不改动：后端、nginx 配置、其余视图、医疗合规红线。

## 3. 回归结果（全部真实执行）

### 3.1 前端单测

- `npm run test -- --run`：**62/62 通过**（58 + 新增 4），11 个测试文件。

### 3.2 生产构建与部署

- `VITE_BASE=/yaoanjian/ VITE_API_BASE=/yaoanjian/api npm run build`：通过（23.23s），最终 bundle **index-FDxT8IYW.js**（1,222,977 B，与公网实拉字节数一致）。
- 服务器 dist 清空重传 + `chmod -R a+rX` + nginx 镜像重建（仅 nginx 容器，backend/mysql/用户数据未动）。
- 容器 index：200 且 `Cache-Control: no-cache`，引用新 bundle；新 JS 200；上一代 bundle 404；宿主反代公网 index/JS 均 200。

### 3.3 公网真实浏览器回归（Playwright + 本机 Chrome 无头，`backend/.run/browser_test3.mjs`）

| # | 用例 | 结果 |
| --- | --- | --- |
| 1 | demo + 错误密码：弹出「用户名或密码错误」提示 | PASS（截图 shots3/01-wrong-password-toast.png 可见顶部红色提示） |
| 2 | 错误密码后停留在登录页（不误跳转） | PASS |
| 3 | 不存在的账号：同样弹错误提示 | PASS |
| 4 | demo 正确密码：登录跳转（/consent） | PASS |
| 5 | 登录后 token 写入 localStorage | PASS |
| 6 | 伪造失效 token 访问 /profile：清登录态并跳回登录页 | PASS（截图 shots3/02-session-expired-redirect.png） |
| 7 | admin 登录跳转 /admin/overview | PASS |
| 8 | 公网首页引用新 bundle index-FDxT8IYW.js | PASS |
| 9 | 常见药品页图片 20/20 加载（DEC-054 不回归） | PASS |

**9/9 通过，0 pageerror / 0 应用控制台错误 / 0 失败请求**。说明：测试故意构造 401，浏览器网络层对 401 响应自动打印的「Failed to load resource」日志属预期（脚本按场景白名单过滤），非应用错误；修复前同场景存在 1 个 AxiosError pageerror，修复后消失。

### 3.4 API 全量验证

- `node scripts/verify_prod_0105.mjs`：**21/21 通过**（登录/查药/RAG/科普 KNOWLEDGE_BASE/风险筛查 HIGH-MATCHED/外部增强 WEB_SEARCH SUCCESS/SSE 163 事件/admin 审计/40301/401 边界/静态资源实拉）。测试会话 24/25/26 已清理（DELETE code=0）。
- 注册接口探活：`POST /api/auth/register` 用已存在用户名 demo 探测 → `409 {"code":40901,"message":"用户名已存在"}`，接口正常且**未写入任何数据**（生产 users=2 不变）。

## 4. 用户侧结论

- 401 的直接原因是**输入的账号在生产库不存在或密码不符**：生产库只有 `demo`（普通用户）与 `admin`（管理员）两个账号，本地开发库注册的账号不会同步到生产。密码见本地 `backend/.run/prod_creds_0105.json`（git 忽略，不在本文档回显）；也可在公网登录页「去注册」自助建号。
- 修复后错误凭据会明确弹「用户名或密码错误」，不再「点了没反应」。
- 旧缓存用户请先 Ctrl+F5 强刷（index 已带 no-cache，此后无需再强刷）。

## 5. 已知限制

1. 其余视图的 onMounted 加载若遇会话过期，仍可能存在同类「瞬时未处理拒绝」控制台噪音（跳转行为正确）；本轮仅修复实测命中的 ProfileView，未对全部视图逐一排查（未实测到的不立 BUG，遵循只记真实问题原则）。
2. 浏览器网络层对任何 401 响应都会打印资源加载日志，属浏览器行为，无法也不必消除。
3. 承接不变：自签名 IP 证书无域名、备份同盘、DeepSeek Key 复用开发、本地哈希嵌入待语义 Key。
