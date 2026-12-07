// DEC-045 补充证据第二轮：优泌林R【贮藏】
import fs from 'node:fs'
import path from 'node:path'

const ROOT = process.cwd()
const KEY = JSON.parse(fs.readFileSync(path.join(ROOT, 'backend', '.run', 'dec044.env.json'), 'utf8')).bochaKey
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
const QUERIES = [
  '重组人胰岛素注射液 优泌林 说明书 贮藏 冰箱冷藏 避免冰冻',
  '优泌林R 常规型 胰岛素 保存方法 未开封 冷藏 2~8'
]
const digest = []
for (const q of QUERIES) {
  const res = await fetch('https://api.bochaai.com/v1/web-search', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${KEY}` },
    body: JSON.stringify({ query: q, freshness: 'noLimit', summary: true, count: 8 })
  })
  const json = await res.json()
  digest.push(`==== ${q}`)
  if (json.code !== 200) digest.push('ERROR ' + json.code)
  else for (const p of json.data?.webPages?.value || []) digest.push(`[${p.siteName || ''}] ${p.name}\n${p.summary || p.snippet || ''}\n${p.url}`)
  console.log(q, json.code)
  await sleep(1200)
}
fs.appendFileSync(path.join(ROOT, 'scripts', '_dec045_storage_digest.txt'), '\n' + digest.join('\n'), 'utf8')
console.log('appended')
