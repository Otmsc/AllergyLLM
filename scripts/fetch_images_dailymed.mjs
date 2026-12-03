// 药安鉴 · DailyMed 药品图片抓取（NLM 官方公开接口）
// 合规说明：
//  - 使用 NLM DailyMed 公开 REST API，仅按药名检索并下载其公开标签图片
//  - 请求间隔 350ms 限速，避免对公共服务造成压力
//  - 图片版权归原持有者，页面需标注来源“DailyMed (NLM)”
//  - 未使用任何需要登录/绕过反爬的站点
//
// 用法：node scripts/fetch_images_dailymed.mjs
// 输入：scripts/_drugs.json（由 SQL 导出）
// 产物：frontend/public/img/drugs/<id>.jpg、scripts/_image_manifest.json、scripts/_image_updates.sql

import fs from 'node:fs'
import path from 'node:path'

const ROOT = process.cwd()
const IMG_DIR = path.join(ROOT, 'frontend', 'public', 'img', 'drugs')
const IN_JSON = path.join(ROOT, 'scripts', '_drugs.json')
const MANIFEST = path.join(ROOT, 'scripts', '_image_manifest.json')
const SQL_OUT = path.join(ROOT, 'scripts', '_image_updates.sql')

const drugs = JSON.parse(fs.readFileSync(IN_JSON, 'utf8'))
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
const norm = (s = '') => String(s).toUpperCase().replace(/[^A-Z0-9]/g, '')

// 中文剂型 → 英文剂型关键词（精确对应，避免胶囊匹配到粉末、片剂匹配到注射液）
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

// 归一化“成分本体”：去掉括号说明、剂型词、盐基后缀，得到可比较的成分名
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

function scoreCandidate(en, form, title) {
  const namePart = String(title || '').split('[')[0].trim()
  if (!namePart) return -1
  // 成分必须一致（忽略盐/剂型/括号）——品牌、厂商不限，实现“宽松但不出错”
  if (baseKey(namePart) !== baseKey(en)) return -1

  const kws = formKeywords(form)
  const upper = namePart.toUpperCase()
  const ANY_FORM = /(TABLET|CAPSULE|POWDER|GRANULE|SOLUTION|SUSPENSION|SYRUP|LIQUID|ELIXIR|DROPS|INJECTION|INJECTABLE|AEROSOL|SPRAY|INHALATION|TINCTURE|ENEMA|SUPPOSITORY)/
  if (!kws.length) return 10
  if (kws.some((k) => upper.includes(k))) return 13            // 成分+剂型都对
  if (ANY_FORM.test(upper)) return -1                          // 明确是别的剂型 → 直接丢弃
  return 10                                                    // 标题未标剂型，无法判断 → 保留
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
    // JPEG 头校验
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
const sql = ['USE allergy_llm;', '']
let ok = 0

for (const d of drugs) {
  if (!d.en) continue
  const key = d.en

  if (!searchCache.has(key)) {
    const url = `https://dailymed.nlm.nih.gov/dailymed/services/v2/spls.json?drug_name=${encodeURIComponent(d.en)}&pagesize=100`
    const json = await getJson(url)
    searchCache.set(key, json?.data || [])
    await sleep(350)
  }
  const list = searchCache.get(key)
  if (!list.length) continue

  // 宽松匹配：按分数排序
  const ranked = list
    .map((s) => ({ setid: s.setid, title: s.title, score: scoreCandidate(d.en, d.form, s.title) }))
    .filter((s) => s.score > 0)
    .sort((a, b) => b.score - a.score)

  let saved = false
  for (const cand of ranked.slice(0, 4)) {
    const mediaJson = await getJson(
      `https://dailymed.nlm.nih.gov/dailymed/services/v2/spls/${cand.setid}/media.json`
    )
    await sleep(350)
    const media = mediaJson?.data?.media || []
    const img = media.find((m) => (m.mime_type || '').includes('image') && m.url)
    if (!img) continue

    const dest = path.join(IMG_DIR, `${d.id}.jpg`)
    const good = await download(img.url, dest)
    await sleep(250)
    if (!good) continue

    const rel = `/img/drugs/${d.id}.jpg`
    sql.push(`UPDATE drug SET image_url='${rel}' WHERE drug_id=${d.id};`)
    manifest.push({
      drugId: d.id,
      name: d.name,
      source: 'DailyMed (NLM)',
      setid: cand.setid,
      title: cand.title,
      score: cand.score,
      file: rel,
      original: img.url
    })
    ok++
    saved = true
    break
  }
  if (!saved) {
    // 保留本地 SVG 示意图，无需更新
  }
  process.stdout.write(`\r已处理 ${manifest.length} 张真实图片 / 当前 ${d.name}      `)
}

fs.writeFileSync(SQL_OUT, sql.join('\n'), 'utf8')
fs.writeFileSync(MANIFEST, JSON.stringify(manifest, null, 2), 'utf8')
console.log(`\n完成：成功下载 ${ok} 张 DailyMed 真实图片`)
console.log(`清单：${MANIFEST}`)
console.log(`SQL：${SQL_OUT}`)
