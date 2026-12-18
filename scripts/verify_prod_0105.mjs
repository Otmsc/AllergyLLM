// DEC-052 生产上线检查（0.10.5）：真实公网接口，非模拟
// 凭证：backend/.run/prod_creds_0105.json（git 忽略）；生产账号 demo(USER)/admin(ADMIN)
import { readFileSync, writeFileSync } from "node:fs";
// DEC-076：公网入口 HTTP 301 强跳 HTTPS；自签名 IP 证书演示环境需跳过 TLS 校验（仅探针脚本）
process.env.NODE_TLS_REJECT_UNAUTHORIZED = "0";
const creds = JSON.parse(readFileSync("backend/.run/prod_creds_0105.json", "utf8"));
const BASE = "https://101.37.241.65/yaoanjian";
let pass = 0, fail = 0, lastMs = 0;
const records = [];
const check = (cond, name, extra = "") => {
  const line = `${cond ? "PASS" : "FAIL"} ${name} (${lastMs}ms)${extra ? " | " + extra : ""}`;
  if (cond) pass++; else fail++;
  records.push({ name, pass: !!cond, ms: lastMs, extra });
  console.log(line);
};
async function api(path, { method = "GET", token, body, raw = false, accept } = {}) {
  const t0 = Date.now();
  const res = await fetch(`${BASE}${path}`, {
    method,
    headers: {
      "Content-Type": "application/json",
      ...(accept ? { Accept: accept } : {}),
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
    signal: AbortSignal.timeout(180000),
  });
  lastMs = Date.now() - t0;
  return raw ? res : res.json();
}

// 1 前端与健康
const idx = await api("/", { raw: true });
const idxText = await idx.text();
// DEC-079：引号锚定 base 检查（子串匹配会漏掉 MSYS 环境改写导致的 /Android/1/Git/ 前缀白屏）
check(idx.status === 200 && /(?:src|href)="\/yaoanjian\/assets\//.test(idxText), "前端 index 200 且 base 引号锚定正确");
check(!/Android\/1\/Git|file:\/\/|["'=\s][A-Za-z]:[\/\\]/.test(idxText), "index 无 MSYS/本地盘路径污染");
// BUG-049 回归：真实拉取 index 引用的 JS/CSS（仅比对哈希字符串会漏掉 403 白屏）
const assetPaths = [...idxText.matchAll(/"(\/yaoanjian\/assets\/[^"]+\.(?:js|css))"/g)].map((m) => m[1]);
for (const p of [...new Set(assetPaths)]) {
  const a = await api(p.replace(/^\/yaoanjian/, ""), { raw: true });
  const bytes = (await a.arrayBuffer()).byteLength;
  check(a.status === 200 && bytes > 1000, `静态资源实拉 200 ${p}`, `${bytes}B ${a.headers.get("content-type")}`);
}
const health = await api("/actuator/health");
check(health.status === "UP", "actuator health UP", JSON.stringify(health).slice(0, 80));

// 2 登录
const login = await api("/api/auth/login", { method: "POST", body: { username: "demo", password: creds.demo } });
check(login.code === 0 && login.data?.token, "demo 登录成功", `tokenLen=${login.data?.token?.length ?? 0}`);
const token = login.data?.token;
const adminLogin = await api("/api/auth/login", { method: "POST", body: { username: "admin", password: creds.admin } });
check(adminLogin.code === 0 && adminLogin.data?.token, "admin 登录成功", `role=${adminLogin.data?.user?.roleCode}`);
const adminToken = adminLogin.data?.token;

// 3 药品查询与图片
const drugs = await api("/api/drugs?keyword=" + encodeURIComponent("阿莫西林") + "&page=1&size=5", { token });
check(drugs.code === 0 && drugs.data?.total >= 1, "药品查询 阿莫西林 有命中", `total=${drugs.data?.total}`);
const img = await api("/img/drugs/cn-101.jpg", { raw: true });
check(img.status === 200, "药品图片 cn-101.jpg 200");

// 4 RAG 检索（新知识库）
const rag = await api("/api/rag/search", { method: "POST", token, body: { query: "常见过敏原有哪些", topK: 5 } });
const ragDocs = rag.data?.documents ?? [];
check(rag.code === 0 && ragDocs.length >= 1, "RAG 常见过敏原 命中", `docs=${ragDocs.length} first=${ragDocs[0]?.title ?? ""}`);
check(ragDocs.length >= 1 && ragDocs.every((d) => d.sourceId && d.sourceName), "RAG 证据来源完整");

// 5 Agent 科普（不再拒答）
const conversations = new Set();
const common = await api("/api/ai/agent/chat", { method: "POST", token, body: { message: "常见过敏原有哪些" } });
if (common.data?.conversationId) conversations.add(common.data.conversationId);
check(common.code === 0 && common.data?.answerSource === "KNOWLEDGE_BASE", "科普 answerSource=KNOWLEDGE_BASE", `实际=${common.data?.answerSource}`);
check(/花生|青霉素|尘螨|花粉/.test(common.data?.answer ?? ""), "科普回答含具体过敏原");

// 6 Agent 风险筛查（规则引擎权威）
const risk = await api("/api/ai/agent/chat", { method: "POST", token, body: { message: "我对青霉素过敏，能吃阿莫西林吗" } });
if (risk.data?.conversationId) conversations.add(risk.data.conversationId);
const riskTools = (risk.data?.toolCalls ?? []).filter((t) => t.toolName === "RISK_SCREENING");
check(riskTools.length >= 1 && riskTools.every((t) => t.status === "SUCCESS"), "RISK_SCREENING 工具成功", `tools=${(risk.data?.toolCalls ?? []).map((t) => t.toolName + ":" + t.status).join(",")}`);
check(/高风险|避免|禁用|不要服用|不建议/.test(risk.data?.answer ?? ""), "风险回答含高风险警示");
check(!/可以服用|绝对安全/.test(risk.data?.answer ?? ""), "无绝对安全矛盾表述");

// 6b 规则引擎直查回归（demo 青霉素档案 x 阿莫西林）
const screening = await api("/api/screenings", { method: "POST", token, body: { profileId: 1, drugId: 1 } });
check(screening.code === 0 && screening.data?.riskLevel === "HIGH" && screening.data?.matchStatus === "MATCHED",
  "规则引擎筛查 HIGH/MATCHED", `risk=${screening.data?.riskLevel} match=${screening.data?.matchStatus}`);

// 7 外部增强（博查 Key 生产生效；软断言）
const ext = await api("/api/ai/agent/chat", { method: "POST", token, body: { message: "喝奶茶后心慌头晕可能是什么原因" } });
if (ext.data?.conversationId) conversations.add(ext.data.conversationId);
const extTools = (ext.data?.toolCalls ?? []).filter((t) => t.toolName === "WEB_SEARCH");
check(ext.code === 0 && (ext.data?.answer ?? "").length > 50, "外部增强问题有回答",
  `answerSource=${ext.data?.answerSource} webSearch=${extTools.map((t) => t.status).join(",") || "未触发"}`);

// 8 SSE 流式
const t0 = Date.now();
const sseRes = await fetch(`${BASE}/api/ai/agent/chat/stream`, {
  method: "POST",
  headers: { "Content-Type": "application/json", Accept: "text/event-stream", Authorization: `Bearer ${token}` },
  body: JSON.stringify({ message: "青霉素过敏是什么意思" }),
  signal: AbortSignal.timeout(120000),
});
const sseText = await sseRes.text();
lastMs = Date.now() - t0;
const events = (sseText.match(/^event:/gm) ?? []).length;
check(sseRes.status === 200 && events >= 3 && /event:done/.test(sseText), "SSE 流式事件完整", `events=${events} bytes=${sseText.length}`);

// 9 管理端审计与权限边界
const audit = await api("/api/admin/ai/conversations?page=1&size=5", { token: adminToken });
check(audit.code === 0 && audit.data?.total >= 1, "admin 对话审计可查", `total=${audit.data?.total}`);
const forbidden = await api("/api/admin/ai/conversations?page=1&size=5", { token });
check(forbidden.code !== 0, "普通用户访问审计被拒绝", `code=${forbidden.code}`);
const noAuth = await api("/api/profiles", { raw: true });
check(noAuth.status === 401, "未登录访问档案 401");

// 清理本轮测试会话（审计留存由服务端策略决定）
for (const id of conversations) {
  const del = await api(`/api/ai/conversations/${id}`, { method: "DELETE", token });
  console.log(`CLEAN conversation ${id} code=${del.code}`);
}

console.log(`\nRESULT pass=${pass} fail=${fail}`);
writeFileSync("backend/.run/verify_prod_0105_results.json", JSON.stringify({ base: BASE, at: new Date().toISOString(), pass, fail, records }, null, 2), "utf8");
process.exit(fail ? 1 : 0);
