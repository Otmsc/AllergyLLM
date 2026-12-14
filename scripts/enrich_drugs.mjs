// 药安鉴 · 本地药库数据补全脚本
// 1) 为 100 种药品生成本地 SVG 药盒示意图（避免远程图中文乱码）
// 2) 按英文通用名调用 openFDA 说明书接口，回填 用法用量 / 功效适应症 / 贮藏
// 3) 英文名、全名由确定性映射填充（不臆造）
// 4) --safety-only：仅补禁忌、不良反应、贮藏的空值并登记来源，不生成图片、不覆盖任何已有字段
//
// 用法：node scripts/enrich_drugs.mjs
// 产物：frontend/public/img/drugs/<id>.svg  +  scripts/_enrich.sql
// 安全补全：node scripts/enrich_drugs.mjs --safety-only
// 产物：scripts/_enrich_safety.sql

import fs from 'node:fs'
import path from 'node:path'

const ROOT = process.cwd()
const SAFETY_ONLY = process.argv.includes('--safety-only')
const IMG_DIR = path.join(ROOT, 'frontend', 'public', 'img', 'drugs')
const SQL_OUT = path.join(ROOT, 'scripts', SAFETY_ONLY ? '_enrich_safety.sql' : '_enrich.sql')

// drug_id, 中文通用名, 商品名, 剂型, 规格, 英文通用名(可空)
const drugs = [
  [100,'阿莫西林胶囊','阿莫仙','胶囊剂','0.25g*24粒','Amoxicillin'],
  [101,'阿莫西林颗粒','再林','颗粒剂','0.125g*12袋','Amoxicillin'],
  [102,'阿莫西林克拉维酸钾片','安奇','片剂','0.375g*6片','Amoxicillin and Clavulanate Potassium'],
  [103,'氨苄西林胶囊','安必仙','胶囊剂','0.25g*24粒','Ampicillin'],
  [104,'青霉素V钾片','苯氧甲基青霉素','片剂','0.25g*24片','Penicillin V Potassium'],
  [105,'头孢克肟胶囊','世福素','胶囊剂','0.1g*6粒','Cefixime'],
  [106,'头孢克肟分散片','世福素','分散片','0.1g*6片','Cefixime'],
  [107,'头孢氨苄胶囊','先锋霉素IV','胶囊剂','0.25g*24粒','Cephalexin'],
  [108,'头孢呋辛酯片','西力欣','片剂','0.25g*6片','Cefuroxime Axetil'],
  [109,'头孢拉定胶囊','先锋霉素VI','胶囊剂','0.25g*24粒','Cephradine'],
  [110,'阿奇霉素片','希舒美','片剂','0.25g*6片','Azithromycin'],
  [111,'阿奇霉素颗粒','再奇','颗粒剂','0.1g*6袋','Azithromycin'],
  [112,'罗红霉素胶囊','仁苏','胶囊剂','0.15g*12粒','Roxithromycin'],
  [113,'克拉霉素片','克拉仙','片剂','0.25g*8片','Clarithromycin'],
  [114,'红霉素肠溶片','红霉素','肠溶片','0.125g*24片','Erythromycin'],
  [115,'左氧氟沙星片','可乐必妥','片剂','0.5g*4片','Levofloxacin'],
  [116,'环丙沙星片','悉复欢','片剂','0.25g*10片','Ciprofloxacin'],
  [117,'诺氟沙星胶囊','氟哌酸','胶囊剂','0.1g*24粒','Norfloxacin'],
  [118,'甲硝唑片','灭滴灵','片剂','0.2g*100片','Metronidazole'],
  [119,'克林霉素胶囊','克林美','胶囊剂','0.15g*12粒','Clindamycin'],
  [120,'布洛芬缓释胶囊','芬必得','胶囊剂','0.3g*20粒','Ibuprofen'],
  [121,'布洛芬混悬液','美林','混悬剂','100ml:2g','Ibuprofen'],
  [122,'布洛芬颗粒','安瑞克','颗粒剂','0.2g*10袋','Ibuprofen'],
  [123,'对乙酰氨基酚片','泰诺林','片剂','0.5g*10片','Acetaminophen'],
  [124,'对乙酰氨基酚混悬滴剂','泰诺林','滴剂','15ml:1.5g','Acetaminophen'],
  [125,'阿司匹林肠溶片','拜阿司匹灵','肠溶片','100mg*30片','Aspirin'],
  [126,'阿司匹林泡腾片','巴米尔','泡腾片','0.5g*10片','Aspirin'],
  [127,'双氯芬酸钠缓释片','扶他林','缓释片','75mg*10片','Diclofenac Sodium'],
  [128,'双氯芬酸钠肠溶片','英太青','肠溶片','25mg*24片','Diclofenac Sodium'],
  [129,'萘普生片','消痛灵','片剂','0.1g*20片','Naproxen'],
  [130,'吲哚美辛肠溶片','消炎痛','肠溶片','25mg*100片','Indomethacin'],
  [131,'塞来昔布胶囊','西乐葆','胶囊剂','0.2g*6粒','Celecoxib'],
  [132,'尼美舒利颗粒','瑞芝清','颗粒剂','1g:50mg*12袋','Nimesulide'],
  [133,'美洛昔康片','莫比可','片剂','7.5mg*7片','Meloxicam'],
  [134,'去痛片','索密痛','片剂','24片',null],
  [135,'奥美拉唑肠溶胶囊','洛赛克','胶囊剂','20mg*7粒','Omeprazole'],
  [136,'奥美拉唑镁肠溶片','洛赛克','肠溶片','20mg*7片','Omeprazole Magnesium'],
  [137,'雷贝拉唑钠肠溶片','波利特','肠溶片','10mg*7片','Rabeprazole Sodium'],
  [138,'泮托拉唑钠肠溶胶囊','泮立苏','胶囊剂','40mg*7粒','Pantoprazole Sodium'],
  [139,'兰索拉唑肠溶片','达克普隆','肠溶片','30mg*14片','Lansoprazole'],
  [140,'法莫替丁片','信法丁','片剂','20mg*24片','Famotidine'],
  [141,'多潘立酮片','吗丁啉','片剂','10mg*30片','Domperidone'],
  [142,'枸橼酸莫沙必利片','加斯清','片剂','5mg*10片','Mosapride Citrate'],
  [143,'铝碳酸镁咀嚼片','达喜','咀嚼片','0.5g*20片','Hydrotalcite'],
  [144,'蒙脱石散','思密达','散剂','3g*10袋','Diosmectite'],
  [145,'乳果糖口服溶液','杜密克','口服液','15ml*6袋','Lactulose'],
  [146,'开塞露','甘油灌肠剂','灌肠剂','20ml*10支','Glycerin'],
  [147,'双歧杆菌三联活菌胶囊','培菲康','胶囊剂','0.21g*24粒',null],
  [148,'复方甘草片','棕色合剂片','片剂','100片',null],
  [149,'复方甘草口服溶液','棕色合剂','口服液','100ml',null],
  [150,'急支糖浆','急支糖浆','糖浆剂','100ml',null],
  [151,'藿香正气水','藿香正气水','酊剂','10ml*10支',null],
  [152,'连花清瘟胶囊','连花清瘟','胶囊剂','0.35g*24粒',null],
  [153,'硝苯地平缓释片','伲福达','缓释片','20mg*30片','Nifedipine'],
  [154,'苯磺酸氨氯地平片','络活喜','片剂','5mg*7片','Amlodipine Besylate'],
  [155,'缬沙坦胶囊','代文','胶囊剂','80mg*7粒','Valsartan'],
  [156,'厄贝沙坦片','安博维','片剂','0.15g*7片','Irbesartan'],
  [157,'氯沙坦钾片','科素亚','片剂','50mg*7片','Losartan Potassium'],
  [158,'酒石酸美托洛尔片','倍他乐克','片剂','25mg*20片','Metoprolol Tartrate'],
  [159,'富马酸比索洛尔片','康忻','片剂','5mg*10片','Bisoprolol Fumarate'],
  [160,'阿托伐他汀钙片','立普妥','片剂','20mg*7片','Atorvastatin Calcium'],
  [161,'瑞舒伐他汀钙片','可定','片剂','10mg*7片','Rosuvastatin Calcium'],
  [162,'辛伐他汀片','舒降之','片剂','20mg*7片','Simvastatin'],
  [163,'硝酸甘油片','耐绞宁','片剂','0.5mg*100片','Nitroglycerin'],
  [164,'单硝酸异山梨酯缓释片','依姆多','缓释片','60mg*7片','Isosorbide Mononitrate'],
  [165,'硫酸氢氯吡格雷片','波立维','片剂','75mg*7片','Clopidogrel Bisulfate'],
  [166,'华法林钠片','华法林','片剂','2.5mg*60片','Warfarin Sodium'],
  [167,'琥珀酸美托洛尔缓释片','倍他乐克','缓释片','47.5mg*7片','Metoprolol Succinate'],
  [168,'氯雷他定片','开瑞坦','片剂','10mg*6片','Loratadine'],
  [169,'氯雷他定糖浆','开瑞坦','糖浆剂','60ml:60mg','Loratadine'],
  [170,'盐酸西替利嗪片','仙特明','片剂','10mg*5片','Cetirizine Hydrochloride'],
  [171,'马来酸氯苯那敏片','扑尔敏','片剂','4mg*100片','Chlorpheniramine Maleate'],
  [172,'孟鲁司特钠咀嚼片','顺尔宁','咀嚼片','5mg*5片','Montelukast Sodium'],
  [173,'布地奈德气雾剂','普米克','气雾剂','200喷','Budesonide'],
  [174,'盐酸氨溴索口服液','沐舒坦','口服液','100ml:0.6g','Ambroxol Hydrochloride'],
  [175,'右美沙芬愈创甘油醚糖浆','艾舒','糖浆剂','120ml','Dextromethorphan Hydrobromide and Guaifenesin'],
  [176,'复方氨酚烷胺片','感康','片剂','12片',null],
  [177,'板蓝根颗粒','板蓝根','颗粒剂','10g*20袋',null],
  [178,'小柴胡颗粒','小柴胡','颗粒剂','10g*6袋',null],
  [179,'复方鲜竹沥液','鲜竹沥','口服液','10ml*6支',null],
  [180,'盐酸二甲双胍片','格华止','片剂','0.5g*20片','Metformin Hydrochloride'],
  [181,'盐酸二甲双胍缓释片','泰白','缓释片','0.5g*30片','Metformin Hydrochloride'],
  [182,'格列美脲片','亚莫利','片剂','2mg*15片','Glimepiride'],
  [183,'阿卡波糖片','拜唐苹','片剂','50mg*30片','Acarbose'],
  [184,'胰岛素注射液','优泌林','注射剂','300U:3ml','Insulin'],
  [185,'左甲状腺素钠片','优甲乐','片剂','50μg*100片','Levothyroxine Sodium'],
  [186,'甲巯咪唑片','他巴唑','片剂','5mg*100片','Methimazole'],
  [187,'格列吡嗪片','美吡达','片剂','5mg*30片','Glipizide'],
  [188,'瑞格列奈片','诺和龙','片剂','1mg*30片','Repaglinide'],
  [189,'吡格列酮片','瑞彤','片剂','15mg*7片','Pioglitazone'],
  [190,'谷维素片','谷维素','片剂','10mg*100片',null],
  [191,'维生素B1片','维生素B1','片剂','10mg*100片','Thiamine'],
  [192,'维生素C片','维生素C','片剂','0.1g*100片','Ascorbic Acid'],
  [193,'甲钴胺片','弥可保','片剂','0.5mg*20片','Mecobalamin'],
  [194,'卡马西平片','得理多','片剂','0.2g*30片','Carbamazepine'],
  [195,'丙戊酸钠片','德巴金','片剂','0.2g*30片','Valproate Sodium'],
  [196,'地西泮片','安定','片剂','2.5mg*100片','Diazepam'],
  [197,'艾司唑仑片','舒乐安定','片剂','1mg*100片','Estazolam'],
  [198,'苯妥英钠片','大仑丁','片剂','0.1g*100片','Phenytoin Sodium'],
  [199,'复合维生素B片','复合维B','片剂','100片','Vitamin B Complex']
]

// ---------- SVG 药盒示意图 ----------
function esc(s = '') {
  return String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;').replace(/'/g, '&apos;')
}
function wrap(name, per = 9, max = 3) {
  const out = []
  for (let i = 0; i < name.length && out.length < max; i += per) out.push(name.slice(i, i + per))
  return out
}
function svgFor(id, name, brand, form, strength) {
  const lines = wrap(name)
  const startY = 210 - (lines.length - 1) * 30
  const nameTspans = lines.map((l, i) =>
    `<tspan x="300" dy="${i === 0 ? 0 : 44}">${esc(l)}</tspan>`).join('')
  const brandLine = brand && brand !== name ? esc(brand) : ''
  const formLine = esc([form, strength].filter(Boolean).join('　·　'))
  return `<svg xmlns="http://www.w3.org/2000/svg" width="600" height="450" viewBox="0 0 600 450" role="img" aria-label="${esc(name)}">
  <rect width="600" height="450" fill="#F2EFE6"/>
  <rect x="1" y="1" width="598" height="448" fill="none" stroke="#D9D2C2" stroke-width="2"/>
  <rect x="1" y="1" width="598" height="46" fill="#191E1B"/>
  <text x="26" y="30" font-family="'SFMono-Regular',Consolas,monospace" font-size="13" letter-spacing="3" fill="#F2EFE6">药安鉴 · 药盒示意</text>
  <text x="574" y="30" text-anchor="end" font-family="'SFMono-Regular',Consolas,monospace" font-size="12" letter-spacing="2" fill="#8E968F">NO.${id}</text>
  <g font-family="'Noto Sans SC','Microsoft YaHei','PingFang SC',sans-serif" font-weight="700" font-size="38" fill="#191E1B" text-anchor="middle">
    <text x="300" y="${startY}">${nameTspans}</text>
  </g>
  <text x="300" y="292" text-anchor="middle" font-family="'Noto Sans SC','Microsoft YaHei',sans-serif" font-size="17" letter-spacing="2" fill="#5E6A61">${brandLine}</text>
  <text x="300" y="326" text-anchor="middle" font-family="'SFMono-Regular',Consolas,monospace" font-size="13" letter-spacing="1" fill="#8C8578">${formLine}</text>
  <line x1="60" y1="352" x2="540" y2="352" stroke="#D9D2C2" stroke-width="1"/>
  <text x="300" y="392" text-anchor="middle" font-family="'Noto Sans SC','Microsoft YaHei',sans-serif" font-size="13" letter-spacing="6" fill="#B32E24">示意图片 · 非实拍</text>
</svg>
`
}

// ---------- openFDA ----------
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
const clean = (v) => {
  if (!v) return ''
  const arr = Array.isArray(v) ? v : [v]
  return arr.join(' ').replace(/\s+/g, ' ').trim()
}
const sqlStr = (s) => {
  if (!s) return 'NULL'
  const text = String(s)
  const limit = SAFETY_ONLY ? 12000 : 1500
  const value = text.length > limit
    ? `${text.slice(0, limit).trimEnd()}……（内容截断，完整章节见来源）`
    : text
  return `'${value.replace(/\\/g, '\\\\').replace(/'/g, "''")}'`
}

// 剂型 → openFDA dosage_form 可接受关键词（用于安全校验，避免拿到别的剂型的说明书）
function allowedForms(cnForm = '') {
  if (/胶囊/.test(cnForm)) return ['CAPSULE']
  if (/咀嚼/.test(cnForm)) return ['CHEWABLE']
  if (/泡腾/.test(cnForm)) return ['EFFERVESCENT']
  if (/颗粒/.test(cnForm)) return ['GRANULE']
  if (/散/.test(cnForm)) return ['POWDER']
  if (/片/.test(cnForm)) return ['TABLET', 'CAPLET']
  if (/混悬/.test(cnForm)) return ['SUSPENSION']
  if (/糖浆/.test(cnForm)) return ['SYRUP']
  if (/滴剂/.test(cnForm)) return ['DROPS']
  if (/口服液|溶液/.test(cnForm)) return ['SOLUTION', 'LIQUID']
  if (/注射/.test(cnForm)) return ['INJECTION', 'INTRAVENOUS', 'INJECTABLE']
  if (/气雾|吸入/.test(cnForm)) return ['AEROSOL', 'SPRAY', 'INHALATION']
  if (/灌肠/.test(cnForm)) return ['ENEMA']
  if (/酊剂/.test(cnForm)) return ['TINCTURE']
  return []
}
const normName = (s = '') => String(s).toLowerCase().replace(/[^a-z0-9]/g, '')

async function fetchLabel(en, cnForm) {
  const q = encodeURIComponent(`openfda.generic_name:"${en}"`)
  const url = `https://api.fda.gov/drug/label.json?search=${q}&limit=10`
  try {
    const ctrl = new AbortController()
    const t = setTimeout(() => ctrl.abort(), SAFETY_ONLY ? 12000 : 20000)
    const res = await fetch(url, { signal: ctrl.signal })
    clearTimeout(t)
    if (!res.ok) return null
    const json = await res.json()
    const results = json?.results || []
    if (!results.length) return null

    const targetName = normName(en)
    const forms = allowedForms(cnForm)

    // 安全闸门 1：通用名必须精确等于目标成分（排除复方产品）
    // 安全闸门 2：剂型关键词需匹配（当 openFDA 提供剂型时）
    const candidates = results.filter((r) => {
      const g = normName((r.openfda?.generic_name || [])[0] || '')
      if (g !== targetName) return false
      const df = (clean(r.openfda?.dosage_form) || clean(r.dosage_forms_and_strengths))
        .toUpperCase().replace(/CAPSULE[- ]SHAPED/g, '')
      if (SAFETY_ONLY && forms.length && !df) return false
      if (forms.length && df && !forms.some((k) => df.includes(k))) return false
      if (/缓释/.test(cnForm) && !/EXTENDED RELEASE|SUSTAINED RELEASE/.test(df)) return false
      if (/肠溶/.test(cnForm) && !/DELAYED RELEASE|ENTERIC/.test(df)) return false
      if (/分散片/.test(cnForm) && !/ORALLY DISINTEGRATING|DISPERSIBLE/.test(df)) return false
      return true
    })
    if (!candidates.length) return null

    // 取字段最完整的一条；安全补全模式同时考虑禁忌和不良反应
    let best = null
    let bestScore = -1
    const scoreFields = SAFETY_ONLY
      ? ['contraindications', 'adverse_reactions', 'storage_and_handling']
      : ['dosage_and_administration', 'indications_and_usage', 'storage_and_handling']
    for (const r of candidates) {
      const score = scoreFields.filter((k) => r[k]).length
      if (score > bestScore) { bestScore = score; best = r }
    }
    if (!best || bestScore <= 0) return null
    const setId = best.set_id || best.id || ''
    return {
      usage: clean(best.dosage_and_administration),
      indications: clean(best.indications_and_usage || best.purpose),
      contraindications: clean(best.contraindications),
      adverseReactions: clean(best.adverse_reactions),
      storage: clean(best.storage_and_handling),
      sourceUrl: setId
        ? `https://api.fda.gov/drug/label.json?search=set_id:${setId}&limit=1`
        : url
    }
  } catch {
    return null
  }
}

// ---------- main ----------
if (!SAFETY_ONLY) fs.mkdirSync(IMG_DIR, { recursive: true })

const cache = new Map() // en|form -> label|null
const lines = SAFETY_ONLY
  ? ['USE allergy_llm;', 'SET NAMES utf8mb4;', 'START TRANSACTION;', '']
  : ['USE allergy_llm;', '']
let enriched = 0
let imgOnly = 0
let safetyFields = 0

if (SAFETY_ONLY) {
  const jobs = [...new Map(drugs.filter((row) => row[5]).map((row) => {
    const key = `${row[5]}|${row[3]}`
    return [key, { key, en: row[5], form: row[3] }]
  })).values()]
  let cursor = 0
  let completed = 0
  const workers = Array.from({ length: Math.min(8, jobs.length) }, async () => {
    while (cursor < jobs.length) {
      const job = jobs[cursor++]
      cache.set(job.key, await fetchLabel(job.en, job.form))
      completed++
      if (completed % 10 === 0 || completed === jobs.length) {
        console.log(`openFDA 抓取进度: ${completed}/${jobs.length}`)
      }
      await sleep(120)
    }
  })
  await Promise.all(workers)
}

for (const [id, name, brand, form, strength, en] of drugs) {
  if (SAFETY_ONLY) {
    if (!en) continue
    const cacheKey = `${en}|${form}`
    if (!cache.has(cacheKey)) {
      cache.set(cacheKey, await fetchLabel(en, form))
      await sleep(280)
    }
    const lab = cache.get(cacheKey)
    if (!lab) continue

    const safetyColumns = {
      contraindications: lab.contraindications,
      adverse_reactions: lab.adverseReactions,
      storage: lab.storage
    }
    const filledColumns = Object.keys(safetyColumns).filter((column) => safetyColumns[column])
    if (!filledColumns.length) continue
    const assignments = filledColumns.map((column) =>
      `${column}=IF(NULLIF(TRIM(${column}), '') IS NULL, ${sqlStr(safetyColumns[column])}, ${column})`)

    lines.push(`-- ${id} ${name}`)
    lines.push(`UPDATE drug SET ${assignments.join(', ')} WHERE drug_id=${id};`)
    lines.push(
      `INSERT INTO knowledge_source (source_name,source_type,publisher,source_url,document_title,license_note) ` +
      `SELECT 'openFDA','OFFICIAL_DATABASE','U.S. Food and Drug Administration',${sqlStr(lab.sourceUrl)},` +
      `${sqlStr(`${name} (${en}) 说明书`)},'openFDA 公共药品标签数据；完整内容以原始说明书为准' WHERE NOT EXISTS ` +
      `(SELECT 1 FROM knowledge_source WHERE source_url=${sqlStr(lab.sourceUrl)});`
    )
    lines.push(
      `INSERT INTO drug_source (drug_id,source_id,source_item_ref,is_primary,verified_status,verified_at) ` +
      `SELECT ${id},source_id,${sqlStr(filledColumns.join(','))},0,'VERIFIED',NOW() FROM knowledge_source ` +
      `WHERE source_url=${sqlStr(lab.sourceUrl)} AND NOT EXISTS (SELECT 1 FROM drug_source ds ` +
      `JOIN knowledge_source ks2 ON ks2.source_id=ds.source_id WHERE ds.drug_id=${id} AND ks2.source_url=${sqlStr(lab.sourceUrl)});`
    )
    lines.push('')
    enriched++
    safetyFields += filledColumns.length
    continue
  }

  // 图片
  const svg = svgFor(id, name, brand, form, strength)
  fs.writeFileSync(path.join(IMG_DIR, `${id}.svg`), svg, 'utf8')

  const imageUrl = `/img/drugs/${id}.svg`
  const fullName = `${name}${brand && brand !== name ? `（${brand}）` : ''} ${strength}`

  let usage = null, indications = null, storage = null, labelVer = '本地药库'

  if (en) {
    const cacheKey = `${en}|${form}`
    if (!cache.has(cacheKey)) {
      cache.set(cacheKey, await fetchLabel(en, form))
      await sleep(280)
    }
    const lab = cache.get(cacheKey)
    if (lab) {
      usage = lab.usage || null
      indications = lab.indications || null
      storage = lab.storage || null
      if (usage || indications) { labelVer = 'openFDA'; enriched++ }
      else imgOnly++
    } else {
      imgOnly++
    }
  } else {
    imgOnly++
  }

  lines.push(
    `UPDATE drug SET image_url=${sqlStr(imageUrl)}, english_name=${sqlStr(en || '')}, ` +
    `full_name=${sqlStr(fullName)}, usage_dosage=${sqlStr(usage)}, ` +
    `indications=${sqlStr(indications)}, storage=${sqlStr(storage)}, ` +
    `label_version=${sqlStr(labelVer)} WHERE drug_id=${id};`
  )
}

if (SAFETY_ONLY) lines.push('COMMIT;', '')
fs.writeFileSync(SQL_OUT, lines.join('\n'), 'utf8')

if (SAFETY_ONLY) {
  console.log(`openFDA 安全字段命中: ${enriched} 种，候选字段 ${safetyFields} 项（SQL 仅填数据库空值）`)
} else {
  console.log(`图片生成: ${drugs.length} 张 -> ${IMG_DIR}`)
  console.log(`openFDA 命中并回填说明书: ${enriched} 种；仅图片+英文名: ${imgOnly} 种`)
}
console.log(`SQL: ${SQL_OUT}`)
console.log(`唯一成分/剂型请求数: ${cache.size}`)
