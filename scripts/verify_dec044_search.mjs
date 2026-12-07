// DEC-044 验证：新科普文档可被 /api/rag/search 命中（真实接口，非模拟）
const BASE = "http://127.0.0.1:8080";

async function login(username, password) {
  const res = await fetch(`${BASE}/api/auth/login`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ username, password }),
  });
  const json = await res.json();
  if (json.code !== 0) throw new Error(`登录失败: ${json.message}`);
  return json.data.token;
}

async function search(token, query, topK = 5) {
  const res = await fetch(`${BASE}/api/rag/search`, {
    method: "POST",
    headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` },
    body: JSON.stringify({ query, topK }),
  });
  const json = await res.json();
  if (json.code !== 0) throw new Error(`检索失败: ${json.message}`);
  return json.data;
}

const token = await login("user", "123456");
const queries = [
  ["常见过敏原有哪些", "常见过敏原"],
  ["芒果有哪些过敏原", "芒果"],
  ["牛奶过敏和乳糖不耐受有什么区别", "乳糖"],
  ["严重过敏反应怎么急救", "急救"],
  ["口腔过敏综合征是什么", "口腔过敏"],
];

let pass = 0;
const results = [];
for (const [query, expectKeyword] of queries) {
  const data = await search(token, query);
  const docs = data.documents ?? data.items ?? [];
  const titles = docs.map((d) => d.title ?? d.documentTitle ?? "");
  const hit = titles.some((t) => t.includes(expectKeyword));
  if (hit) pass++;
  results.push({ query, hit, titles });
  console.log(`${hit ? "PASS" : "FAIL"} [${query}] -> ${titles.join(" | ") || "(无结果)"}`);
}
console.log(`RESULT ${pass}/${queries.length}`);
const { writeFileSync } = await import("node:fs");
writeFileSync("scripts/_dec044_search_check.json", JSON.stringify(results, null, 2), "utf8");
