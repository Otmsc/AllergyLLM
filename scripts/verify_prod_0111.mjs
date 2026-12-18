// DEC-070 生产升级补充断言（0.11.1）：管理端 AI 质量统计 + days clamp + 权限边界 + 版本 bundle 切换
// 凭证：backend/.run/prod_creds_0105.json（git 忽略）；先跑 scripts/verify_prod_0105.mjs 产生真实 LLM 调用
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
async function api(path, { method = "GET", token, body, raw = false } = {}) {
  const t0 = Date.now();
  const res = await fetch(`${BASE}${path}`, {
    method,
    headers: {
      "Content-Type": "application/json",
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
    signal: AbortSignal.timeout(60000),
  });
  lastMs = Date.now() - t0;
  return raw ? res : res.json();
}

// 1 登录
const adminLogin = await api("/api/auth/login", { method: "POST", body: { username: "admin", password: creds.admin } });
check(adminLogin.code === 0 && adminLogin.data?.token, "admin 登录成功");
const adminToken = adminLogin.data?.token;
const demoLogin = await api("/api/auth/login", { method: "POST", body: { username: "demo", password: creds.demo } });
const demoToken = demoLogin.data?.token;

// 2 统计接口结构（V010 ai_llm_usage + 工具审计聚合）
const stats = await api("/api/admin/ai/stats?days=7", { token: adminToken });
const d = stats.data;
check(stats.code === 0 && d?.days === 7 && d?.tools && d?.completion && d?.llm,
  "stats days=7 结构完整", `tools=${d?.tools?.total} llmCalls=${d?.llm?.calls} cost=${d?.llm?.estimatedCostYuan}`);
check(typeof d?.llm?.estimatedCostYuan === "number" && typeof d?.tools?.successRate === "number"
  && typeof d?.completion?.completionRate === "number", "stats 成本/成功率/完成率字段为数值");
check((d?.llm?.calls ?? 0) >= 1, "用量表已记录真实 LLM 调用（V010 生效）", `calls=${d?.llm?.calls} p95=${d?.llm?.p95ElapsedMs}ms`);

// 3 days clamp（1..90）
const hi = await api("/api/admin/ai/stats?days=999", { token: adminToken });
check(hi.code === 0 && hi.data?.days === 90, "days=999 钳制到 90");
const lo = await api("/api/admin/ai/stats?days=0", { token: adminToken });
check(lo.code === 0 && lo.data?.days === 1, "days=0 钳制到 1");

// 4 权限边界
const forbidden = await api("/api/admin/ai/stats?days=7", { token: demoToken });
check(forbidden.code !== 0, "普通用户访问统计被拒", `code=${forbidden.code}`);
const noAuth = await api("/api/admin/ai/stats", { raw: true });
check(noAuth.status === 401, "未登录访问统计 401");

// 5 版本 bundle 切换（历史主 JS 应 404，当前主 JS 动态解析实拉 200；DEC-076 起不再硬编码哈希）
const oldJs = await api("/assets/index-BKlF6efB.js", { raw: true });
check(oldJs.status === 404, "旧 bundle index-BKlF6efB.js 404");
const prevJs = await api("/assets/index-DeN5TfAU.js", { raw: true });
check(prevJs.status === 404, "上一版 bundle index-DeN5TfAU.js 404");
const idxRes = await api("/", { raw: true });
const idxText = await idxRes.text();
const cur = idxText.match(/\/yaoanjian\/(assets\/index-[^"']+\.js)/);
check(idxRes.status === 200 && !!cur, "index 200 且可解析当前主 JS");
const newJs = await api("/" + cur[1], { raw: true });
const bytes = (await newJs.arrayBuffer()).byteLength;
check(newJs.status === 200 && bytes > 1000000, `当前 bundle ${cur[1]} 实拉 200`, `${bytes}B`);

console.log(`\nRESULT pass=${pass} fail=${fail}`);
writeFileSync("backend/.run/verify_prod_0111_results.json",
  JSON.stringify({ base: BASE, at: new Date().toISOString(), pass, fail, records }, null, 2), "utf8");
process.exit(fail ? 1 : 0);
