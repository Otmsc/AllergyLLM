// DEC-045 补充证据：CN 1/2/3/184 说明书【贮藏】项（博查 web-search，Key 不入仓库）
import fs from 'node:fs'
import path from 'node:path'

const ROOT = process.cwd()
const KEY = JSON.parse(fs.readFileSync(path.join(ROOT, 'backend', '.run', 'dec044.env.json'), 'utf8')).bochaKey
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))

const QUERIES = [
  { id: 1, q: '阿莫西林胶囊 说明书 贮藏 遮光 密封保存' },
  { id: 2, q: '头孢克肟片 说明书 贮藏 密封 阴凉干燥处' },
  { id: 3, q: '芬必得 布洛芬缓释胶囊 说明书 贮藏 密封保存' },
  { id: 184, q: '优泌林R 重组人胰岛素注射液 贮藏 2-8℃ 避光 不得冷冻 冰箱' }
]

async function search(q) {
  const res = await fetch('https://api.bochaai.com/v1/web-search', {
    method: 'POST',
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
}

const results = []
const digest = []
for (const item of QUERIES) {
  const r = await search(item.q)
  results.push({ drugId: item.id, query: item.q, ...r })
  digest.push(`==== drug ${item.id} :: ${item.q}`)
  if (r.error) digest.push('ERROR ' + r.error)
  else for (const p of r.pages) digest.push(`[${p.siteName || ''}] ${p.name}\n${p.summary || p.snippet || ''}\n${p.url}`)
  console.log(`drug ${item.id}: ${r.error ? 'ERROR' : (r.pages?.length || 0) + ' pages'}`)
  await sleep(1200)
}
fs.writeFileSync(path.join(ROOT, 'scripts', '_dec045_storage_evidence.json'), JSON.stringify(results, null, 2), 'utf8')
fs.writeFileSync(path.join(ROOT, 'scripts', '_dec045_storage_digest.txt'), digest.join('\n'), 'utf8')
console.log('saved storage evidence')
