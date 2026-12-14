// DEC-067 T3 更高并发压测：drug/rag 阶梯 20→50→100 VU（各含 25s 稳态窗口）+ SSE 5→10 VU。
// 用法：k6 run -e BASE_URL=http://127.0.0.1:8082 -e RUN_START_MS=<epoch毫秒> scripts/loadtest/k6_stress.js
// 前置：teststack.ps1 start -ManagementEndpoints health,metrics；run_stress.ps1 已预热 6 条 RAG 查询。
// RAG 查询向量命中 EmbeddingService LRU 缓存（T3 新增），稳态为 DB/缓存路径；
// SSE 场景真实调用 DeepSeek（问题全部取知识库内，避免外部搜索配额）。
// 阈值沿用 DEC-047 口径：失败率<2%、drug p95<3s、rag p95<5s、SSE 错误<3；不达标如实报告。
import http from 'k6/http';
import { check, sleep } from 'k6';
import { Trend, Counter } from 'k6/metrics';

const BASE = __ENV.BASE_URL || 'http://127.0.0.1:8082';
const USER = __ENV.LOAD_USER || 'user';
const PASS = __ENV.LOAD_PASS || '123456';
const RUN_START = Number(__ENV.RUN_START_MS || 0);

const drugLatency = new Trend('drug_latency', true);
const ragLatency = new Trend('rag_latency', true);
const sseLatency = new Trend('sse_latency', true);
const sseEvents = new Counter('sse_events_total');
const sseErrors = new Counter('sse_errors_total');

// 时间轴：drug 0–115s；rag 125–240s；sse 250–330s。
// 稳态窗口（含 ramp 后的 hold 段）用于分阶段阈值；ramp/冷却段打 stage=ramp 不计入分阶段阈值。
const DRUG_WINDOWS = [
  { from: 10, to: 35, stage: 'vu20' },
  { from: 45, to: 70, stage: 'vu50' },
  { from: 80, to: 105, stage: 'vu100' },
];
const RAG_OFFSET = 125;
const SSE_WINDOWS = [
  { from: 260, to: 285, stage: 'vu5' },
  { from: 295, to: 320, stage: 'vu10' },
];

function stageTag(windows, offset) {
  if (!RUN_START) return 'untagged';
  const elapsed = (Date.now() - RUN_START) / 1000 - (offset || 0);
  for (const w of windows) {
    if (elapsed >= w.from && elapsed < w.to) return w.stage;
  }
  return 'ramp';
}

const rampStages = [
  { duration: '10s', target: 20 },
  { duration: '25s', target: 20 },
  { duration: '10s', target: 50 },
  { duration: '25s', target: 50 },
  { duration: '10s', target: 100 },
  { duration: '25s', target: 100 },
  { duration: '10s', target: 0 },
];

export const options = {
  scenarios: {
    drug_query: {
      executor: 'ramping-vus', startVUs: 1, exec: 'drugQuery', startTime: '0s',
      stages: rampStages,
    },
    rag_search: {
      executor: 'ramping-vus', startVUs: 1, exec: 'ragSearch', startTime: '125s',
      stages: rampStages,
    },
    sse_chat: {
      executor: 'ramping-vus', startVUs: 1, exec: 'sseChat', startTime: '250s',
      stages: [
        { duration: '10s', target: 5 },
        { duration: '25s', target: 5 },
        { duration: '10s', target: 10 },
        { duration: '25s', target: 10 },
        { duration: '10s', target: 0 },
      ],
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.02'],
    drug_latency: ['p(95)<3000'],
    rag_latency: ['p(95)<5000'],
    'drug_latency{stage:vu20}': ['p(95)<3000'],
    'drug_latency{stage:vu50}': ['p(95)<3000'],
    'drug_latency{stage:vu100}': ['p(95)<3000'],
    'rag_latency{stage:vu20}': ['p(95)<5000'],
    'rag_latency{stage:vu50}': ['p(95)<5000'],
    'rag_latency{stage:vu100}': ['p(95)<5000'],
    sse_latency: ['p(95)<60000'],
    sse_errors_total: ['count<3'],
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

export function drugQuery(data) {
  const kw = DRUG_KEYWORDS[Math.floor(Math.random() * DRUG_KEYWORDS.length)];
  const stage = stageTag(DRUG_WINDOWS, 0);
  const res = http.get(
    `${BASE}/api/drugs?keyword=${encodeURIComponent(kw)}&page=1&size=10`,
    { headers: authHeaders(data, false), tags: { name: 'drug_query', stage } });
  drugLatency.add(res.timings.duration, { stage });
  check(res, {
    'drug status 200': (r) => r.status === 200,
    'drug code 0': (r) => r.json('code') === 0,
  });
  sleep(0.5);
}

export function ragSearch(data) {
  const q = RAG_QUERIES[Math.floor(Math.random() * RAG_QUERIES.length)];
  const stage = stageTag(DRUG_WINDOWS, RAG_OFFSET);
  const res = http.post(`${BASE}/api/rag/search`,
    JSON.stringify({ query: q, topK: 5 }),
    { headers: authHeaders(data, true), tags: { name: 'rag_search', stage } });
  ragLatency.add(res.timings.duration, { stage });
  check(res, {
    'rag status 200': (r) => r.status === 200,
    'rag code 0': (r) => r.json('code') === 0,
  });
  sleep(0.5);
}

export function sseChat(data) {
  const q = SSE_QUERIES[Math.floor(Math.random() * SSE_QUERIES.length)];
  const stage = stageTag(SSE_WINDOWS, 0);
  // SSE 用普通 http.post 读到流结束：验证并发下流式响应能否完整收束
  const res = http.post(`${BASE}/api/ai/agent/chat/stream`,
    JSON.stringify({ message: q, topK: 5 }),
    { headers: authHeaders(data, true), timeout: '120s', tags: { name: 'sse_chat', stage } });
  sseLatency.add(res.timings.duration, { stage });
  const body = res.body || '';
  const events = (body.match(/data:/g) || []).length;
  sseEvents.add(events);
  const ok = res.status === 200 && events > 0 && !/event:\s*error/.test(body);
  if (!ok) sseErrors.add(1);
  check(res, { 'sse complete': () => ok });
  sleep(1);
}
