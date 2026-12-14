// DEC-044 图片修正：
//  1) drug 9（ASPIRIN 81 MG）被宽松匹配误配到 NON-ASPIRIN（对乙酰氨基酚）产品图，
//     重新按严格匹配抓取单一成分阿司匹林（优先 81mg）图片；
//  2) drug 3（布洛芬缓释胶囊，演示药）首轮未匹配，按胶囊剂型严格匹配重试。
// 产物：覆盖对应 jpg、更新 _dec044_image_manifest.json 与 _dec044_image_updates.sql
import fs from 'node:fs'
import path from 'node:path'

const IMG_DIR = path.join(process.cwd(), 'frontend', 'public', 'img', 'drugs')
const MANIFEST = 'scripts/_dec044_image_manifest.json'
const SQL = 'scripts/_dec044_image_updates.sql'
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))

async function getJson(url) {
  const res = await fetch(url, { headers: { 'User-Agent': 'YaoAnJian/1.0 (educational project)' }, signal: AbortSignal.timeout(20000) })
  if (!res.ok) return null
  return res.json()
}
async function download(url, dest) {
  const res = await fetch(url, { headers: { 'User-Agent': 'YaoAnJian/1.0 (educational project)' }, signal: AbortSignal.timeout(30000) })
  if (!res.ok) return false
  const buf = Buffer.from(await res.arrayBuffer())
  if (buf.length < 1024 || buf[0] !== 0xff || buf[1] !== 0xd8) return false
  fs.writeFileSync(dest, buf)
  return true
}

// 单一成分判定：括号内活性成分只含目标词；标题排除 NON- 前缀陷阱
function singleIngredient(title, ingredient) {
  const upper = title.toUpperCase()
  if (upper.includes('NON-' + ingredient)) return false
  const m = upper.match(/\(([^)]*)\)/)
  const actives = m ? m[1] : upper.split('[')[0]
  const parts = actives.split(/,| AND /).map((s) => s.trim()).filter(Boolean)
  return parts.length > 0 && parts.every((p) => p.replace(/[^A-Z]/g, '').includes(ingredient))
}

async function fetchFor(drugId, query, filter, prefer) {
  const list = (await getJson(`https://dailymed.nlm.nih.gov/dailymed/services/v2/spls.json?drug_name=${encodeURIComponent(query)}&pagesize=100`))?.data || []
  await sleep(350)
  const ranked = list
    .filter((s) => singleIngredient(s.title, filter.ingredient) && (!filter.extra || filter.extra(s.title.toUpperCase())))
    .sort((a, b) => (prefer(b.title.toUpperCase()) ? 1 : 0) - (prefer(a.title.toUpperCase()) ? 1 : 0))
  for (const cand of ranked.slice(0, 4)) {
    const media = await getJson(`https://dailymed.nlm.nih.gov/dailymed/services/v2/spls/${cand.setid}/media.json`)
    await sleep(350)
    const img = (media?.data?.media || []).find((m) => (m.mime_type || '').includes('image') && m.url)
    if (!img) continue
    const ok = await download(img.url, path.join(IMG_DIR, `${drugId}.jpg`))
    await sleep(250)
    if (ok) return { drugId, query, source: 'DailyMed (NLM)', setid: cand.setid, title: cand.title, file: `/img/drugs/${drugId}.jpg`, original: img.url, fixed: true }
  }
  return null
}

const m = JSON.parse(fs.readFileSync(MANIFEST, 'utf8'))
let sql = fs.readFileSync(SQL, 'utf8')

// drug 9：严格阿司匹林，优先 81 mg
const nine = await fetchFor(9, 'aspirin', { ingredient: 'ASPIRIN' }, (t) => t.includes('81'))
if (nine) {
  m.manifest = m.manifest.filter((x) => x.drugId !== 9)
  m.manifest.push(nine)
  console.log('FIXED drug 9 ->', nine.title)
} else {
  // 抓取失败则移除错误图片与 SQL 行，保持无图状态
  fs.rmSync(path.join(IMG_DIR, '9.jpg'), { force: true })
  m.manifest = m.manifest.filter((x) => x.drugId !== 9)
  m.misses.push({ drugId: 9, query: 'ASPIRIN (strict retry)', candidates: -1 })
  sql = sql.split('\n').filter((l) => !l.includes('WHERE drug_id=9;')).join('\n')
  console.log('REMOVED drug 9 wrong image (no strict candidate)')
}

// drug 3：布洛芬胶囊剂型
const three = await fetchFor(3, 'ibuprofen', { ingredient: 'IBUPROFEN', extra: (t) => t.includes('CAPSULE') }, (t) => t.includes('CAPSULE'))
if (three) {
  m.manifest.push(three)
  m.misses = m.misses.filter((x) => x.drugId !== 3)
  if (!sql.includes('WHERE drug_id=3;')) sql += `UPDATE drug SET image_url='/img/drugs/3.jpg' WHERE drug_id=3;\n`
  console.log('FIXED drug 3 ->', three.title)
} else {
  console.log('MISS drug 3 (no capsule candidate)')
}

fs.writeFileSync(MANIFEST, JSON.stringify(m, null, 2), 'utf8')
fs.writeFileSync(SQL, sql, 'utf8')
console.log(`manifest=${m.manifest.length} misses=${m.misses.length}`)
