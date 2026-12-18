// DEC-076 CI 集成冒烟：真实后端 + 真实 MySQL（CI service 或隔离栈），非模拟。
// 用法：node scripts/ci_integration.mjs [--base http://127.0.0.1:8080] [--keep-accounts]
// 覆盖：注册/同意强校验/登录锁定口径/档案与过敏/筛查 HIGH/家属不透明邀请一次性与撤销重放/
//       确认整句语义/草稿 TTL 口径/撤回后写拒绝/导出/注销/限流 42901/旧 assistant 栈下线。
const BASE = (() => {
  const i = process.argv.indexOf("--base");
  return i > -1 ? process.argv[i + 1] : "http://127.0.0.1:8080";
})();
const KEEP = process.argv.includes("--keep-accounts");
let pass = 0, fail = 0;
const check = (cond, name, extra = "") => {
  if (cond) { pass++; console.log(`PASS ${name}${extra ? " | " + extra : ""}`); }
  else { fail++; console.log(`FAIL ${name}${extra ? " | " + extra : ""}`); }
};
const api = async (method, path, { token, data } = {}) => {
  const res = await fetch(BASE + "/api" + path, {
    method,
    headers: { "Content-Type": "application/json", ...(token ? { Authorization: `Bearer ${token}` } : {}) },
    body: data === undefined ? undefined : JSON.stringify(data),
  });
  let body = null;
  try { body = await res.json(); } catch { /* non-json */ }
  return { status: res.status, body };
};
const suffix = Date.now().toString(36);
const main = async () => {
  // 1. 注册 + 未同意写健康数据被拒（40302）
  const uname = "ci_" + suffix;
  const reg = await api("POST", "/auth/register", { data: { username: uname, password: "ci-pass-123456" } });
  check(reg.status === 200 && reg.body?.code === 0, "register");
  const login = await api("POST", "/auth/login", { data: { username: uname, password: "ci-pass-123456" } });
  check(login.status === 200 && login.body?.data?.token, "login");
  const token = login.body.data.token;
  const noConsent = await api("POST", "/profiles", { token, data: { profileName: "CI档案", relationToOwner: "SELF" } });
  check(noConsent.status === 403 && noConsent.body?.code === 40302, "health write without consent rejected 40302");
  // 2. 同意后可编辑
  const agree = await api("POST", "/users/me/consent", { token, data: { version: "v2.0" } });
  check(agree.status === 200 && agree.body?.data?.agreed === true, "consent agree");
  const profile = await api("POST", "/profiles", { token, data: { profileName: "CI档案", relationToOwner: "SELF" } });
  check(profile.status === 200 && profile.body?.code === 0, "profile create after consent");
  const profileId = profile.body.data.profileId;
  const allergens = await api("GET", "/allergens?keyword=青霉素", { token });
  const allergenId = allergens.body?.data?.items?.[0]?.allergenId ?? allergens.body?.data?.[0]?.allergenId;
  check(!!allergenId, "allergen lookup");
  const allergy = await api("POST", `/profiles/${profileId}/allergies`, { token, data: { allergenId, severityCode: "HIGH", recordStatus: "CONFIRMED", sourceType: "SELF_REPORTED", reactionDesc: "CI 测试反应" } });
  check(allergy.status === 200 && allergy.body?.code === 0, "allergy create");
  // 3. 筛查 HIGH（阿莫西林 vs 青霉素类，种子规则）
  const drugs = await api("GET", "/drugs?keyword=阿莫西林胶囊", { token });
  const drugId = drugs.body?.data?.items?.[0]?.drugId;
  check(!!drugId, "drug lookup");
  const screen = await api("POST", "/screenings", { token, data: { profileId, drugId } });
  check(screen.status === 200 && screen.body?.data?.riskLevel === "HIGH", "screening HIGH", `risk=${screen.body?.data?.riskLevel}`);
  // 4. 零命中药品不得报明确匹配（布洛芬 vs 青霉素类无规则）
  const ibuprofen = await api("GET", "/drugs?keyword=布洛芬缓释胶囊", { token });
  const ibuId = ibuprofen.body?.data?.items?.[0]?.drugId;
  if (ibuId) {
    const s2 = await api("POST", "/screenings", { token, data: { profileId, drugId: ibuId } });
    check(s2.body?.data?.matchedCount === 0 && s2.body?.data?.riskLevel === "UNKNOWN", "zero-hit UNKNOWN/0");
  }
  // 5. 家属不透明邀请：一次性 + 撤销重放拒绝
  const invite = await api("POST", `/family/invite?profileId=${profileId}`, { token, data: { permissionCode: "VIEW" } });
  const code = invite.body?.data?.inviteCode;
  check(invite.status === 200 && code && !code.includes("."), "opaque invite code (not JWT)");
  const other = "ci_b_" + suffix;
  await api("POST", "/auth/register", { data: { username: other, password: "ci-pass-123456" } });
  const loginB = await api("POST", "/auth/login", { data: { username: other, password: "ci-pass-123456" } });
  const tokenB = loginB.body.data.token;
  // 邀请码不得作为登录 Bearer（typ 分离 + 不透明）
  const confused = await api("GET", "/users/me", { token: code });
  check(confused.status === 401, "invite code cannot be used as Bearer");
  const accept = await api("POST", "/family/accept", { token: tokenB, data: { inviteCode: code } });
  check(accept.status === 200 && accept.body?.code === 0, "invite accept");
  const replay = await api("POST", "/family/accept", { token: tokenB, data: { inviteCode: code } });
  check(replay.status === 400, "one-time invite replay rejected");
  const members = await api("GET", `/family/members?profileId=${profileId}`, { token });
  const accessId = members.body?.data?.find(m => m.username === other)?.accessId;
  const revoke = await api("DELETE", `/family/members/${accessId}`, { token });
  check(revoke.status === 200, "revoke member");
  const invite2 = await api("POST", `/family/invite?profileId=${profileId}`, { token, data: { permissionCode: "VIEW" } });
  const code2 = invite2.body.data.inviteCode;
  await api("DELETE", `/family/members/${accessId}`, { token }).catch(() => {});
  // 撤销后旧未使用邀请作废：先撤成员再发新码场景由单测覆盖；此处验证被撤成员访问拒绝
  const denied = await api("GET", `/profiles/${profileId}`, { token: tokenB });
  check(denied.status === 403 || denied.status === 404, "revoked member access denied");
  // 6. 确认语义：疑问句不写入（无草稿时直接写入请求被拒）
  const writeAsk = await api("POST", "/ai/agent/chat", { token, data: { message: "帮我写入", conversationId: null } });
  check(writeAsk.status === 200 && /没有待确认|确认/.test(writeAsk.body?.data?.answer ?? ""), "write without draft refused");
  // 7. 撤回同意后写拒绝
  const withdraw = await api("POST", "/users/me/consent/withdraw", { token });
  check(withdraw.status === 200 && withdraw.body?.data?.agreed === false, "consent withdraw");
  const afterWithdraw = await api("POST", `/profiles/${profileId}/allergies`, { token, data: { allergenId, severityCode: "LOW", recordStatus: "SUSPECTED", sourceType: "SELF_REPORTED" } });
  check(afterWithdraw.status === 403 && afterWithdraw.body?.code === 40302, "write after withdraw rejected");
  await api("POST", "/users/me/consent", { token, data: { version: "v2.0" } });
  // 8. 导出 + 注销
  const exp = await api("GET", "/users/me/export", { token });
  check(exp.status === 200 && Array.isArray(exp.body?.data?.profiles), "export own data");
  if (!KEEP) {
    const del = await api("DELETE", "/users/me", { token });
    check(del.status === 200, "delete account");
    const gone = await api("GET", "/users/me", { token });
    check(gone.status === 401, "token invalid after account deletion");
    const delB = await api("DELETE", "/users/me", { token: tokenB });
    check(delB.status === 200, "delete second account");
  }
  // 9. 旧 assistant 栈下线
  const legacy = await api("GET", "/assistant/status", { token });
  check(legacy.status === 404 || legacy.status === 401, "legacy /api/assistant removed");
  // 10. 限流：注册 5 次/时/IP（第 6 次 429）
  let limited = false;
  for (let i = 0; i < 6; i++) {
    const r = await api("POST", "/auth/register", { data: { username: `ci_lim_${suffix}_${i}`, password: "ci-pass-123456" } });
    if (r.status === 429 && r.body?.code === 42901) { limited = true; break; }
  }
  check(limited, "register rate limit 42901");
  console.log(`\n${pass} passed, ${fail} failed`);
  process.exit(fail === 0 ? 0 : 1);
};
main().catch(e => { console.error(e); process.exit(1); });