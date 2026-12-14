// DEC-067 T4 小时级浸泡：60 分钟低负载长稳（drug 2 VU + rag 2 VU + SSE 1 VU）。
// 用法：k6 run -e BASE_URL=http://127.0.0.1:8082 -e RUN_START_MS=<epoch毫秒> scripts/loadtest/k6_soak.js
// 目的：内存/连接泄漏只在小时级尺度显形（DEC-047 的 200 秒压测覆盖不了，AI_TEST_REPORT §10.7）。
// SSE 约 35–60s 一次 ≈ 60–100 次真实 DeepSeek 调用（问题取知识库内，避免外部搜索配额）。
// 前后半程打 half:h1/h2 标签，用于「失败率/延迟不随时间恶化」的量化对比。
import http from 'k6/http';
import { check, sleep } from 'k6';
import { Trend, Counter } from 'k6/metrics';

const BASE = __ENV.BASE_URL || 'http://127.0.0.1:8082';
const USER = __ENV.LOAD_USER || 'user';
const PASS = __ENV.LOAD_PASS || '123456';
const RUN_START = Number(__ENV.RUN_START_MS || 0);
const DURATION = __ENV.SOAK_DURATION || '60m';

const drugLatency = new Trend('drug_latency', true);
const ragLatency = new Trend('rag_latency', true);
const sseLatency = new Trend('sse_latency', true);
const sseEvents = new Counter('sse_events_total');
const sseErrors = new Counter('sse_errors_total');

function halfTag() {
  if (!RUN_START) return 'untagged';
  return (Date.now() - RUN_START) / 1000 < 1800 ? 'h1' : 'h2';
}

export const options = {
  scenarios: {
    drug_query: { executor: 'constant-vus', vus: 2, duration: DURATION, exec: 'drugQuery' },
    rag_search: { executor: 'constant-vus', vus: 2, duration: DURATION, exec: 'ragSearch' },
    sse_chat: { executor: 'constant-vus', vus: 1, duration: DURATION, exec: 'sseChat' },
  },
  thresholds: {
    http_req_failed: ['rate<0.02'],
    'http_req_failed{half:h1}': ['rate<0.02'],
    'http_req_failed{half:h2}': ['rate<0.02'],
    drug_latency: ['p(95)<3000'],
    rag_latency: ['p(95)<5000'],
    'drug_latency{half:h1}': ['p(95)<3000'],
    'drug_latency{half:h2}': ['p(95)<3000'],
    'rag_latency{half:h1}': ['p(95)<5000'],
    'rag_latency{half:h2}': ['p(95)<5000'],
    sse_latency: ['p(95)<60000'],
    sse_errors_total: ['count<1'],
  },
};

const DRUG_KEYWORDS = ['阿莫西林', '布洛芬', '头孢', '氯雷他定', '二甲双胍', '蒙脱石'];
const RAG_QUERIES = [
  '阿莫西林胶囊的禁忌是什么',
  '常见的过敏原有哪些种类',
  '布洛芬缓释胶囊成人一次吃多少',
  '牛奶过敏和乳糖不耐受是一回事吗',
  '青霉素过敏的人能吃阿莫仙吗',
  '严重过敏反应怎么急救',
];
const SSE_QUERIES = [
  '阿莫西林胶囊的禁忌是什么',
  '常见过敏原有哪些',
  '布洛芬和对乙酰氨基酚退烧有什么区别',
];

export function setup() {
  const res = http.post(`${BASE}/api/auth/login`,
    JSON.stringify({ username: USER, password: PASS }),
    { headers: { 'Content-Type': 'application/json' } });
  const body = res.json();
  if (!body || body.code !== 0) {
    throw new Error(`登录失败: ${res.status} ${res.body}`);
  }
  return { token: body.data.token };
}

function authHeaders(data, json) {
  const h = { Authorization: `Bearer ${data.token}` };
  if (json) h['Content-Type'] = 'application/json';
  return h;
}

function lowLoadSleep() {
  sleep(5 + Math.random() * 10);
}

export function drugQuery(data) {
  const kw = DRUG_KEYWORDS[Math.floor(Math.random() * DRUG_KEYWORDS.length)];
  const half = halfTag();
  const res = http.get(
    `${BASE}/api/drugs?keyword=${encodeURIComponent(kw)}&page=1&size=10`,
    { headers: authHeaders(data, false), tags: { name: 'drug_query', half } });
  drugLatency.add(res.timings.duration, { half });
  check(res, {
    'drug status 200': (r) => r.status === 200,
    'drug code 0': (r) => r.json('code') === 0,
  });
  lowLoadSleep();
}

export function ragSearch(data) {
  const q = RAG_QUERIES[Math.floor(Math.random() * RAG_QUERIES.length)];
  const half = halfTag();
  const res = http.post(`${BASE}/api/rag/search`,
    JSON.stringify({ query: q, topK: 5 }),
    { headers: authHeaders(data, true), tags: { name: 'rag_search', half } });
  ragLatency.add(res.timings.duration, { half });
  check(res, {
    'rag status 200': (r) => r.status === 200,
    'rag code 0': (r) => r.json('code') === 0,
  });
  lowLoadSleep();
}

export function sseChat(data) {
  const q = SSE_QUERIES[Math.floor(Math.random() * SSE_QUERIES.length)];
  const half = halfTag();
  const res = http.post(`${BASE}/api/ai/agent/chat/stream`,
    JSON.stringify({ message: q, topK: 5 }),
    { headers: authHeaders(data, true), timeout: '120s', tags: { name: 'sse_chat', half } });
  sseLatency.add(res.timings.duration, { half });
  const body = res.body || '';
  const events = (body.match(/data:/g) || []).length;
  sseEvents.add(events);
  const ok = res.status === 200 && events > 0 && !/event:\s*error/.test(body);
  if (!ok) sseErrors.add(1);
  check(res, { 'sse complete': () => ok });
  // 控制真实调用频率 ≈ 35–60s 一次（响应本身 10–25s）
  sleep(25 + Math.random() * 15);
}
