# 回归记录：公网全链路浏览器巡检与修复（DEC-054，2026-12-07）

## 1. 背景

用户报「现在点击登录没反应」，要求一次把所有问题测试解决。本轮首次引入**真实浏览器测试**（Playwright + 本机 Chrome 无头，1440×900，ignoreHTTPSErrors），此前验证均为 curl/API 层，存在浏览器行为盲区。

## 2. 登录问题取证结论

- 干净浏览器实测：打开公网首页 → 自动跳转 /login；填 demo 账号**未勾选协议**点登录 → 顶部弹出「请先阅读并勾选同意相关协议」（截图可见）；**勾选后**点登录 → 成功跳转 /profile，localStorage 写入 allergy_token。admin 同法登录 → /admin/overview。
- **「点击登录没反应」未能在干净浏览器复现**。可能诱因（均已处理或说明）：① 未勾选协议且 3 秒自动消失的警示被忽略；② 浏览器缓存旧 index/旧 bundle（BUG-052 已修）；③ Google Fonts 渲染阻塞导致页面卡死观感（BUG-051 已修）；④ Chrome 自动把 HTTP 升级为 HTTPS，自签名证书需用户手动信任一次（已知限制，无域名无法办正式证书）。
- 另实测：Chrome 访问 http://101.37.241.65/yaoanjian/ 会自行升级 HTTPS（curl 不升级，此前 curl 验证未发现）；HTTP 与 HTTPS 两条链路 API 均正常。

## 3. 发现并修复的缺陷

| 编号 | 级别 | 缺陷 | 修复 |
| --- | --- | --- | --- |
| BUG-050 | P1 | 药品图片 `/img/...` 根绝对路径缺 `/yaoanjian` 部署前缀，公网全 404（含占位图） | 新增 `utils/assets.js resolveAssetUrl()`，CommonDrugs/DrugDetail/Result 三视图统一走 helper |
| BUG-051 | P2 | index.html 引用 Google Fonts 渲染阻塞样式表，国内 ERR_CONNECTION_RESET/挂起 → 白屏卡死风险 | 删除外链，本地字体栈兜底（国内用户此前本就加载不到，视觉无损失） |
| BUG-052 | P2 | 容器 nginx index.html 无 Cache-Control → 浏览器启发式缓存旧首页；服务器 dist 残留新旧两代产物 | `location = /index.html` 加 no-cache（含安全头重复声明）；dist 清空重传，与本地构建完全一致 |

## 4. 复现步骤

- BUG-050：公网打开 /common-drugs，Network 中 `/img/drugs/*.jpg`（无 /yaoanjian 前缀）全 404。
- BUG-051：国内网络打开公网首页，Network 中 fonts.googleapis.com 请求 ERR_CONNECTION_RESET；网络挂起时首屏白屏。
- BUG-052：`curl -I http://101.37.241.65/yaoanjian/` 响应无 Cache-Control；升级后旧浏览器缓存 index 仍引用旧 bundle。

## 5. 回归结果（全部真实执行）

| # | 检查项 | 结果 | 证据 |
| --- | --- | --- | --- |
| 1 | vitest | PASS | **58/58**（+5：resolveAssetUrl 空值/透传/根 base/子路径 base/相对路径） |
| 2 | 生产构建 | PASS | 30.55s，VITE_BASE=/yaoanjian/，新 bundle index-CnPnKg3H.js，index 无 fonts 外链 |
| 3 | 服务器部署 | PASS | dist 清空重传 + chmod + nginx 重建；index 响应含 `Cache-Control: no-cache`；新 JS 200（1,222,977B）；/img/drugs/229.jpg 与占位图 200；旧 bundle 404（产物与本地一致） |
| 4 | 浏览器：demo 登录 | PASS | 勾选协议后跳转成功 |
| 5 | 浏览器：常见药品图片 | PASS | **20/20 张加载成功**，URL 均带 /yaoanjian/img/ 前缀 |
| 6 | 浏览器：药品详情图片 | PASS | /drugs/1 图片 naturalWidth>0 |
| 7 | 浏览器：查药流程 | PASS | 输入阿莫西林 → /candidates 候选页正常 |
| 8 | 浏览器：AI 助手 SSE | PASS | 「常见过敏原有哪些」流式回答完成，含八类致敏物质具体内容 + 5 张已审核证据卡（截图目检） |
| 9 | 浏览器：admin 登录 + 对话审计页 | PASS | /admin/overview、/admin/conversations 正常渲染 |
| 10 | 浏览器：全程 console/网络 | PASS | **0 pageerror、0 console.error、0 失败请求、0 外部字体请求** |
| 11 | API 回归 verify_prod_0105.mjs | PASS | **21/21**（登录/药品/RAG/科普 KNOWLEDGE_BASE/风险 HIGH-MATCHED/外部增强/SSE 162 事件/审计/40301/401） |

- 浏览器测试合计 **9/9**；截图存 `backend/.run/shots2/`（git 忽略）。
- 测试会话清理：19/18/14/23（浏览器与 SSE 残留）及 20/21/22（API 回归）均 DELETE code=0。

## 6. 残余与说明

- 「点击登录没反应」本体未复现；若用户仍遇到，先 Ctrl+F5 强刷（旧缓存 index 指向已删除的旧 bundle 会白屏），并确认已勾选协议、已信任自签名证书。
- HTTPS 仍为自签名 IP 证书（无域名，已知限制）；Chrome 会自动升级 HTTPS，首次需手动信任。
- 后端保持 **0.10.5** 零改动；本轮仅前端 + nginx 配置。
- 未覆盖：移动端视口浏览器巡检、注册流程端到端（避免在生产库造测试用户）。
