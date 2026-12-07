// DEC-045 说明书文本核验：CN 演示药 1/2/3 + 184 优泌林R（博查多源证据落盘）
// Key 仅从 git 忽略的 backend/.run/dec044.env.json 读取；限速 1.2s
// 用法：node scripts/dec045_text_probe.mjs
// 产物：scripts/_dec045_text_evidence.json、scripts/_dec045_text_digest.txt
import fs from 'node:fs'
import path from 'node:path'

const ROOT = process.cwd()
const KEY = JSON.parse(fs.readFileSync(path.join(ROOT, 'backend', '.run', 'dec044.env.json'), 'utf8')).bochaKey
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))

const QUERIES = [
  { id: 1, q: '阿莫西林胶囊 0.25g 说明书 用法用量 适应症 禁忌 不良反应 贮藏' },
  { id: 1, q: '阿莫西林胶囊 说明书 青霉素过敏禁用 不良反应 皮疹' },
  { id: 2, q: '头孢克肟片 说明书 用法用量 适应症 禁忌 不良反应 贮藏' },
  { id: 2, q: '头孢克肟片 0.1g 说明书 头孢菌素过敏禁用' },
  { id: 3, q: '布洛芬缓释胶囊 0.3g 芬必得 说明书 用法用量 适应症 禁忌 不良反应' },
  { id: 3, q: '布洛芬缓释胶囊 说明书 阿司匹林哮喘禁用 孕妇禁用 贮藏' },
  { id: 184, q: '优泌林R 重组人胰岛素注射液 笔芯 300IU 3ml 说明书 用法用量 适应症' },
  { id: 184, q: '优泌林R 重组人胰岛素注射液 说明书 低血糖 禁忌 不良反应 贮藏 2-8℃' },
  { id: 184, q: '优泌林 常规 重组人胰岛素注射液 礼来 笔芯 规格 3ml:300单位' }
]

async function search(q) {
  const ctrl = new AbortController()
  const t = setTimeout(() => ctrl.abort(), 30000)
  try {
    const res = await fetch('https://api.bochaai.com/v1/web-search', {
      method: 'POST', signal: ctrl.signal,
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${KEY}` },
      body: JSON.stringify({ query: q, freshness: 'noLimit', summary: true, count: 8 })
    })
    const json = await res.json()
    if (json.code !== 200) return { error: `code ${json.code}: ${json.msg || ''}` }
    return {
      pages: (json.data?.webPages?.value || []).map((p) => ({
        name: p.name, url: p.url, siteName: p.siteName, snippet: p.snippet, summary: p.summary
      }))
    }
  } catch (e) {
    return { error: String(e) }
  } finally {
    clearTimeout(t)
  }
}

const results = []
const digest = []
for (const item of QUERIES) {
  const r = await search(item.q)
  results.push({ drugId: item.id, query: item.q, ...r })
  digest.push(`==== drug ${item.id} :: ${item.q}`)
  if (r.error) digest.push('ERROR ' + r.error)
  else for (const p of r.pages) digest.push(`[${p.siteName || ''}] ${p.name}\n${p.summary || p.snippet || ''}\n${p.url}`)
  console.log(`drug ${item.id}: ${r.error ? 'ERROR' : (r.pages?.length || 0) + ' pages'} :: ${item.q.slice(0, 30)}`)
  await sleep(1200)
}
fs.writeFileSync(path.join(ROOT, 'scripts', '_dec045_text_evidence.json'), JSON.stringify(results, null, 2), 'utf8')
fs.writeFileSync(path.join(ROOT, 'scripts', '_dec045_text_digest.txt'), digest.join('\n'), 'utf8')
console.log('saved evidence + digest')
