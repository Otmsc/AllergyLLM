// DEC-044 端到端验证：科普问答命中新知识库 + 风险筛查回归 + 新批准规则生效
// 前置：8080 后端运行中；user/123456（profileId=7，青霉素过敏档案）
const BASE = "http://127.0.0.1:8080";

async function api(path, { method = "GET", token, body } = {}) {
  const res = await fetch(`${BASE}${path}`, {
    method,
    headers: {
      "Content-Type": "application/json",
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
    signal: AbortSignal.timeout(180000),
  });
  return res.json();
}

let pass = 0, fail = 0;
function check(cond, name, extra = "") {
  if (cond) { pass++; console.log(`PASS ${name}${extra ? " | " + extra : ""}`); }
  else { fail++; console.log(`FAIL ${name}${extra ? " | " + extra : ""}`); }
}

const login = await api("/api/auth/login", { method: "POST", body: { username: "user", password: "123456" } });
if (login.code !== 0) throw new Error("登录失败: " + login.message);
const token = login.data.token;
const conversations = new Set();
const results = [];

async function ask(message) {
  const r = await api("/api/ai/agent/chat", { method: "POST", token, body: { message } });
  if (r.code !== 0) throw new Error(`agent 调用失败: ${r.message}`);
  if (r.data.conversationId) conversations.add(r.data.conversationId);
  results.push({ message, answerSource: r.data.answerSource, answer: r.data.answer, toolCalls: r.data.toolCalls, evidence: r.data.evidence });
  return r.data;
}

// 1. 常见过敏原科普：应命中新审核科普而非拒答/档案
const common = await ask("常见过敏原有哪些");
const commonKs = (common.toolCalls ?? []).filter((t) => t.toolName === "KNOWLEDGE_SEARCH");
check(common.answerSource === "KNOWLEDGE_BASE", "常见过敏原 answerSource=KNOWLEDGE_BASE", `实际=${common.answerSource}`);
check(commonKs.length >= 1 && commonKs.every((t) => t.status === "SUCCESS"), "KNOWLEDGE_SEARCH 调用成功");
check(!/未检索到|未收录|无法列出/.test(common.answer), "不再输出未检索到话术");
check(/花生|青霉素|尘螨|花粉/.test(common.answer), "回答含具体过敏原内容");
check(!(common.toolCalls ?? []).some((t) => t.toolName === "PROFILE_ALLERGY"), "科普问题不劫持个人档案");

// 2. 芒果过敏原：此前只能走通用知识/外部增强，现应命中已审核科普
const mango = await ask("芒果有哪些过敏原");
check(mango.answerSource === "KNOWLEDGE_BASE", "芒果过敏原 answerSource=KNOWLEDGE_BASE", `实际=${mango.answerSource}`);
const mangoEvidence = JSON.stringify(mango.evidence ?? []);
check(mangoEvidence.includes("芒果"), "证据引用新芒果科普文档");

// 3. 风险筛查回归：青霉素档案 -> 阿莫西林 仍 MATCHED/HIGH
const amox = await api("/api/screenings", { method: "POST", token, body: { profileId: 7, drugId: 1 } });
const amoxRisk = amox.data?.riskResult ?? amox.data;
check(amox.code === 0 && JSON.stringify(amox.data).includes("MATCHED") && JSON.stringify(amox.data).includes("HIGH"),
  "阿莫西林筛查 MATCHED/HIGH 回归", JSON.stringify(amoxRisk).slice(0, 200));

// 4. 新批准规则生效：青霉素V钾片（drug 104，本轮新增成分链接+规则）
const penv = await api("/api/screenings", { method: "POST", token, body: { profileId: 7, drugId: 104 } });
check(penv.code === 0 && JSON.stringify(penv.data).includes("MATCHED") && JSON.stringify(penv.data).includes("HIGH"),
  "青霉素V钾片命中新批准规则 MATCHED/HIGH", JSON.stringify(penv.data).slice(0, 300));

// 清理测试会话
for (const id of conversations) {
  const del = await api(`/api/ai/conversations/${id}`, { method: "DELETE", token });
  console.log(`CLEAN conversation ${id} code=${del.code}`);
}

console.log(`RESULT pass=${pass} fail=${fail}`);
const { writeFileSync } = await import("node:fs");
writeFileSync("scripts/_dec044_agent_check.json", JSON.stringify({ pass, fail, results, amox: amox.data, penv: penv.data }, null, 2), "utf8");
