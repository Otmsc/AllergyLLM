// DEC-044 · DailyMed 药品图片补齐（NLM 官方公开接口）
// 合规说明：
//  - 使用 NLM DailyMed 公开 REST API，仅按药名检索并下载其公开标签图片
//  - 请求间隔 350ms 限速；图片版权归原持有者
//  - 前端对 .jpg 固定显示“图片来源：DailyMed (NLM) · 非本药实拍，仅供参考”
// 用法：node scripts/fetch_images_dec044.mjs
// 输入：scripts/_dec044_plan.json 的 imageDrugs
// 产物：frontend/public/img/drugs/<id>.jpg、scripts/_dec044_image_manifest.json、
//       scripts/_dec044_image_updates.sql（不覆盖旧 _image_manifest.json）

import fs from 'node:fs'
import path from 'node:path'

const ROOT = process.cwd()
const IMG_DIR = path.join(ROOT, 'frontend', 'public', 'img', 'drugs')
const plan = JSON.parse(fs.readFileSync(path.join(ROOT, 'scripts', '_dec044_plan.json'), 'utf8'))
const MANIFEST = path.join(ROOT, 'scripts', '_dec044_image_manifest.json')
const SQL_OUT = path.join(ROOT, 'scripts', '_dec044_image_updates.sql')

const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
const norm = (s = '') => String(s).toUpperCase().replace(/[^A-Z0-9]/g, '')

function formKeywords(cn = '') {
  if (/片/.test(cn)) return ['TABLET', 'CAPLET']
  if (/胶囊/.test(cn)) return ['CAPSULE']
  if (/颗粒/.test(cn)) return ['GRANULE']
  if (/散/.test(cn)) return ['POWDER']
  if (/口服液|糖浆|混悬|滴剂|合剂|溶液/.test(cn)) return ['SOLUTION', 'SUSPENSION', 'SYRUP', 'LIQUID', 'ELIXIR', 'DROPS']
  if (/注射/.test(cn)) return ['INJECTION', 'INTRAVENOUS', 'INJECTABLE']
  if (/气雾|吸入/.test(cn)) return ['AEROSOL', 'SPRAY', 'INHALATION']
  if (/酊剂/.test(cn)) return ['TINCTURE']
  if (/灌肠/.test(cn)) return ['ENEMA', 'SUPPOSITORY']
  return []
}

const SALTS = [
  'HYDROCHLORIDE', 'HYDROBROMIDE', 'SODIUM', 'POTASSIUM', 'CALCIUM', 'MAGNESIUM',
  'MALEATE', 'TARTRATE', 'BESYLATE', 'FUMARATE', 'SUCCINATE', 'CITRATE',
  'MONONITRATE', 'DINITRATE', 'SULFATE', 'ACETATE', 'PHOSPHATE', 'MESYLATE',
  'BITARTRATE', 'AXETIL', 'HYDRATE'
]
const FORM_WORDS = /\b(TABLET|TABLETS|CAPSULE|CAPSULES|CAPLET|CAPLETS|POWDER|GRANULE|GRANULES|SOLUTION|SUSPENSION|SYRUP|LIQUID|ELIXIR|DROPS|INJECTION|INTRAVENOUS|INJECTABLE|AEROSOL|SPRAY|INHALATION|TINCTURE|ENEMA|SUPPOSITORY|FILM COATED|DELAYED RELEASE|EXTENDED RELEASE|FOR ORAL|ORAL|TOPICAL|USP|BP)\b/g

function baseKey(raw) {
  let s = String(raw || '').split('[')[0].toUpperCase()
  s = s.replace(/\([^)]*\)/g, ' ')
  s = s.replace(FORM_WORDS, ' ')
  let n = norm(s)
  for (const salt of SALTS) {
    if (n.endsWith(salt) && n.length > salt.length + 2) { n = n.slice(0, -salt.length); break }
  }
  return n
}

function scoreCandidate(d, title) {
  const namePart = String(title || '').split('[')[0].trim()
  if (!namePart) return -1
  if (d.match === 'contains') {
    // 宽松匹配：标题包含目标成分即可（前端有“非本药实拍”免责声明）
    return norm(namePart).includes(norm(d.contains)) ? 10 : -1
  }
  if (baseKey(namePart) !== baseKey(d.query)) return -1
  const kws = formKeywords(d.form || '')
  const upper = namePart.toUpperCase()
  const ANY_FORM = /(TABLET|CAPSULE|POWDER|GRANULE|SOLUTION|SUSPENSION|SYRUP|LIQUID|ELIXIR|DROPS|INJECTION|INJECTABLE|AEROSOL|SPRAY|INHALATION|TINCTURE|ENEMA|SUPPOSITORY)/
  if (!kws.length) return 10
  if (kws.some((k) => upper.includes(k))) return 13
  if (ANY_FORM.test(upper)) return -1
  return 10
}

async function getJson(url) {
  const ctrl = new AbortController()
  const t = setTimeout(() => ctrl.abort(), 20000)
  try {
    const res = await fetch(url, { signal: ctrl.signal, headers: { 'User-Agent': 'YaoAnJian/1.0 (educational project)' } })
    if (!res.ok) return null
    return await res.json()
  } catch {
    return null
  } finally {
    clearTimeout(t)
  }
}

async function download(url, dest) {
  const ctrl = new AbortController()
  const t = setTimeout(() => ctrl.abort(), 30000)
  try {
    const res = await fetch(url, { signal: ctrl.signal, headers: { 'User-Agent': 'YaoAnJian/1.0 (educational project)' } })
    if (!res.ok) return false
    const buf = Buffer.from(await res.arrayBuffer())
    if (buf.length < 1024 || buf[0] !== 0xff || buf[1] !== 0xd8) return false
    fs.writeFileSync(dest, buf)
    return true
  } catch {
    return false
  } finally {
    clearTimeout(t)
  }
}

const searchCache = new Map()
const manifest = []
const misses = []
const sql = ['USE allergy_llm;', '']

for (const d of plan.imageDrugs) {
  const dest = path.join(IMG_DIR, `${d.id}.jpg`)
  if (fs.existsSync(dest)) {
    // 幂等：本地已有图片则只确保 SQL 存在
    sql.push(`UPDATE drug SET image_url='/img/drugs/${d.id}.jpg' WHERE drug_id=${d.id};`)
    manifest.push({ drugId: d.id, query: d.query, source: 'DailyMed (NLM)', file: `/img/drugs/${d.id}.jpg`, reused: true })
    continue
  }
  if (!searchCache.has(d.query)) {
    const url = `https://dailymed.nlm.nih.gov/dailymed/services/v2/spls.json?drug_name=${encodeURIComponent(d.query)}&pagesize=100`
    searchCache.set(d.query, (await getJson(url))?.data || [])
    await sleep(350)
  }
  const list = searchCache.get(d.query)
  const ranked = list
    .map((s) => ({ setid: s.setid, title: s.title, score: scoreCandidate(d, s.title) }))
    .filter((s) => s.score > 0)
    .sort((a, b) => b.score - a.score)

  let saved = false
  for (const cand of ranked.slice(0, 4)) {
    const mediaJson = await getJson(`https://dailymed.nlm.nih.gov/dailymed/services/v2/spls/${cand.setid}/media.json`)
    await sleep(350)
    const img = (mediaJson?.data?.media || []).find((m) => (m.mime_type || '').includes('image') && m.url)
    if (!img) continue
    const good = await download(img.url, dest)
    await sleep(250)
    if (!good) continue
    sql.push(`UPDATE drug SET image_url='/img/drugs/${d.id}.jpg' WHERE drug_id=${d.id};`)
    manifest.push({
      drugId: d.id, query: d.query, source: 'DailyMed (NLM)', setid: cand.setid,
      title: cand.title, score: cand.score, file: `/img/drugs/${d.id}.jpg`, original: img.url
    })
    saved = true
    break
  }
  if (!saved) misses.push({ drugId: d.id, query: d.query, candidates: list.length })
  process.stdout.write(`\r已处理 ${manifest.length}/${plan.imageDrugs.length} 当前 drug ${d.id}      `)
}

fs.writeFileSync(SQL_OUT, sql.join('\n') + '\n', 'utf8')
fs.writeFileSync(MANIFEST, JSON.stringify({ manifest, misses }, null, 2), 'utf8')
console.log(`\n完成：图片 ${manifest.length} 张，未匹配 ${misses.length} 个`)
console.log(`清单：${MANIFEST}\nSQL：${SQL_OUT}`)
