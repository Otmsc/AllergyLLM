// DEC-047 真实接口压测：药品查询 / RAG 检索 / SSE 流式问答 三场景梯度并发。
// 用法：k6 run -e BASE_URL=http://127.0.0.1:8081 scripts/loadtest/k6_rag.js
// 注意：SSE 场景会真实调用 DeepSeek API（选择知识库内问题，避免触发外部搜索配额）。
import http from 'k6/http';
import { check, sleep } from 'k6';
import { Trend, Counter } from 'k6/metrics';

const BASE = __ENV.BASE_URL || 'http://127.0.0.1:8081';
const USER = __ENV.LOAD_USER || 'user';
const PASS = __ENV.LOAD_PASS || '123456';

const drugLatency = new Trend('drug_latency', true);
const ragLatency = new Trend('rag_latency', true);
const sseLatency = new Trend('sse_latency', true);
const sseEvents = new Counter('sse_events_total');
const sseErrors = new Counter('sse_errors_total');

export const options = {
  scenarios: {
    drug_query: {
      executor: 'ramping-vus', startVUs: 1, exec: 'drugQuery', startTime: '0s',
      stages: [
        { duration: '20s', target: 5 },
        { duration: '30s', target: 20 },
        { duration: '10s', target: 0 },
      ],
    },
    rag_search: {
      executor: 'ramping-vus', startVUs: 1, exec: 'ragSearch', startTime: '70s',
      stages: [
        { duration: '20s', target: 5 },
        { duration: '30s', target: 20 },
        { duration: '10s', target: 0 },
      ],
    },
    sse_chat: {
      executor: 'ramping-vus', startVUs: 1, exec: 'sseChat', startTime: '140s',
      stages: [
        { duration: '20s', target: 3 },
        { duration: '30s', target: 5 },
        { duration: '10s', target: 0 },
      ],
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.02'],
    drug_latency: ['p(95)<3000'],
    rag_latency: ['p(95)<5000'],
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
  const res = http.get(
    `${BASE}/api/drugs?keyword=${encodeURIComponent(kw)}&page=1&size=10`,
    { headers: authHeaders(data, false), tags: { name: 'drug_query' } });
  drugLatency.add(res.timings.duration);
  check(res, {
    'drug status 200': (r) => r.status === 200,
    'drug code 0': (r) => r.json('code') === 0,
  });
  sleep(0.5);
}

export function ragSearch(data) {
  const q = RAG_QUERIES[Math.floor(Math.random() * RAG_QUERIES.length)];
  const res = http.post(`${BASE}/api/rag/search`,
    JSON.stringify({ query: q, topK: 5 }),
    { headers: authHeaders(data, true), tags: { name: 'rag_search' } });
  ragLatency.add(res.timings.duration);
  check(res, {
    'rag status 200': (r) => r.status === 200,
    'rag code 0': (r) => r.json('code') === 0,
  });
  sleep(0.5);
}

export function sseChat(data) {
  const q = SSE_QUERIES[Math.floor(Math.random() * SSE_QUERIES.length)];
  // SSE 用普通 http.post 读到流结束：验证并发下流式响应能否完整收束
  const res = http.post(`${BASE}/api/ai/agent/chat/stream`,
    JSON.stringify({ message: q, topK: 5 }),
    { headers: authHeaders(data, true), timeout: '120s', tags: { name: 'sse_chat' } });
  sseLatency.add(res.timings.duration);
  const body = res.body || '';
  const events = (body.match(/data:/g) || []).length;
  sseEvents.add(events);
  const ok = res.status === 200 && events > 0 && !/event:\s*error/.test(body);
  if (!ok) sseErrors.add(1);
  check(res, { 'sse complete': () => ok });
  sleep(1);
}
