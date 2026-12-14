// DEC-045 US 药说明书字段核验：openFDA drug label API（FDA 官方标签，免费权威）
// 按商品名精确短语匹配，失败再按通用名+厂商；证据落盘供人工核对后入库
// 用法：node scripts/dec045_openfda_probe.mjs
// 产物：scripts/_dec045_openfda_evidence.json、scripts/_dec045_openfda_digest.txt
import fs from 'node:fs'
import path from 'node:path'

const ROOT = process.cwd()
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))

// 与 drug 表一致的 US 药清单（drug_id/brand/generic/labeler）
const DRUGS = [
  [4, 'Ibuprofen Dye Free', 'IBUPROFEN', 'CVS Pharmacy'],
  [6, 'Ibuprofen', 'IBUPROFEN', 'Aurobindo Pharma Limited'],
  [7, 'Low Dose Aspirin', 'ASPIRIN', 'P & L Development, LLC'],
  [8, 'GOODYS MAX', 'ACETAMINOPHEN, ASPIRIN, AND CAFFEINE', 'Medtech Products Inc.'],
  [9, 'Aspirin Enteric Coated', 'ASPIRIN 81 MG', 'Lodaat LLC'],
  [10, 'Extra Strength Headache, Caseys 4good', 'ACETAMINOPHEN, ASPIRIN, CAFFEINE TABLET', "Lil' Drug Store Products, Inc."],
  [11, 'Medique APAP', 'ACETAMINOPHEN', 'Unifirst First Aid Corporation'],
  [200, 'D-92', 'CHELIDONIUM MAJUS', 'DNA Labs, Inc.'],
  [201, 'D-84', 'MILK THISTLE', 'DNA Labs, Inc.'],
  [202, 'Farmasi BB', 'AVOBENZONE', 'TAN ALIZE'],
  [203, 'Farmasi BB Cream LIGHT to MEDIUM 02', 'TITANIUM DIOXIDE', 'TAN ALIZE'],
  [204, 'Note BB 500', 'OCTINOXATE', 'ALTONA COSMETICS'],
  [205, 'Amazonian Clay BB Tinted Moisturizer Broad Spectrum SPF 20 Sunscreen Ivory', 'TITANIUM DIOXIDE AND ZINC OXIDE', 'Tarte, Inc'],
  [206, 'BB Tint 30 BS SPF 30', 'ZINC OXIDE AND TITANIUM DIOXIDE', 'Allure Labs'],
  [207, 'ERBORIAN - BB CREME AU GINSENG DORE SPF 20', 'OCTINOXATE', 'LABORATOIRES M&L'],
  [208, 'RUBY-FILL', 'RUBIDIUM RB 82', 'Jubilant DraxImage Inc.'],
  [209, 'CardioGen-82', 'RUBIDIUM CHLORIDE RB-82', 'Bracco Diagnostics Inc'],
  [210, 'Earth', 'AUR MET', 'NET Remedies'],
  [211, 'Allergy', 'ALLIUM SAT', 'Net Remedies'],
  [212, 'Maximum Strength PEPCID AC Icy Cool Mint', 'FAMOTIDINE', 'Kenvue Brands LLC'],
  [214, 'Germs Be Gone Antiseptic Hand Sanitizer Clean and Fresh', 'ALCOHOL', 'Rejoice Industries Canada Inc.'],
  [215, 'Hongdongsam dongan-be', 'FERMENTED VINEGAR BASE', 'Hyosungwon'],
  [216, 'Monat Be Clarified Acne-Clearing Moisturizer', 'SALICYLIC ACID', 'Cosmax Usa, Corporation'],
  [217, 'Secret Clinical Invisible Solid Couldnt Be Lovelier', 'ALUMINUM ZIRCONIUM TETRACHLOROHYDREX GLY', 'Procter & Gamble'],
  [218, 'Dolce and Gabbana Blueberry Nutri Tint SPF 20 9C Light Medium', 'ZINC OXIDE', 'Dolce & Gabbana Beauty'],
  [219, 'Nora BE', 'NORETHINDRONE', 'Teva Pharmaceuticals, Inc.'],
  [220, 'Equate Dry Scalp 2 in 1 Dandruff Anti-Dandruff', 'PYRITHIONE ZINC', 'Wal-Mart Stores, Inc.'],
  [221, 'DCH Nerve Pain Relief', 'LIDOCAINE 4%, MENTHOL 1%', 'Derma Care Research Labs, LLC'],
  [222, 'IOPIDINE 1%', 'APRACLONIDINE HYDROCHLORIDE OPHTHALMIC SOLUTION', 'Harrow Eye, LLC'],
  [223, 'Novonail Solution', 'TOLNAFTATE 1%', 'Derma Care Research Labs, LLC'],
  [224, 'Crest 3D White Fresh Mint', 'SODIUM FLUORIDE', 'Procter & Gamble'],
  [225, 'TERUFLEX Blood Anticoagulant Citrate Phosphate Dextrose Adenine (CPDA-1) for Collection of 450mL of Blood', 'CITRIC ACID', 'Terumo Corporation'],
  [226, 'Allergena Zone 1 Kids Grasses, Trees and Weeds', 'ECHINACEA', 'Meditrend, Inc.'],
  [227, 'Equate Calaspray', 'PRAMOXINE HCL 1%, ZINC ACETATE 0.1%', 'Walmart Inc'],
  [228, 'Equate Cortisone', 'HYDROCORTISONE 1%', 'Walmart Inc'],
  [229, 'DICLOFENAC SODIUM', 'DICLOFENAC SODIUM TOPICAL GEL, 1%', 'NuCare Pharmaceuticals,Inc.']
]

const SECTIONS = ['indications_and_usage', 'dosage_and_administration', 'contraindications',
  'adverse_reactions', 'storage_and_handling', 'warnings', 'purpose', 'active_ingredient']

async function getJson(url) {
  const ctrl = new AbortController()
  const t = setTimeout(() => ctrl.abort(), 25000)
  try {
    const res = await fetch(url, { signal: ctrl.signal, headers: { 'User-Agent': 'YaoAnJian/1.0 (educational project)' } })
    if (res.status === 404) return { notFound: true }
    if (!res.ok) return { error: 'HTTP ' + res.status }
    return await res.json()
  } catch (e) {
    return { error: String(e) }
  } finally {
    clearTimeout(t)
  }
}

function esc(s) { return String(s).replace(/["\\]/g, ' ').replace(/\s+/g, ' ').trim() }

function pick(label) {
  const out = { setId: label.set_id, version: label.version, effectiveTime: label.effective_time,
    brand: label.openfda?.brand_name?.[0], generic: label.openfda?.generic_name?.[0],
    labeler: label.openfda?.manufacturer_name?.[0],
    activeIngredients: label.active_ingredient, purpose: label.purpose }
  for (const s of SECTIONS) if (label[s]) out[s] = label[s].join('\n').slice(0, 4000)
  return out
}

const results = []
const digest = []
for (const [id, brand, generic, labeler] of DRUGS) {
  let r = await getJson(`https://api.fda.gov/drug/label.json?search=openfda.brand_name:%22${encodeURIComponent(esc(brand))}%22&limit=2`)
  let via = 'brand'
  await sleep(500)
  if (r.notFound || r.error || !r.results?.length) {
    r = await getJson(`https://api.fda.gov/drug/label.json?search=openfda.generic_name:%22${encodeURIComponent(esc(generic))}%22&limit=2`)
    via = 'generic'
    await sleep(500)
  }
  const entry = { drugId: id, brand, via, ok: !!(r.results && r.results.length) }
  if (r.results?.length) entry.labels = r.results.map(pick)
  else entry.why = r.error || 'not found'
  results.push(entry)
  digest.push(`==== drug ${id} [${brand}] via ${via}: ${entry.ok ? 'FOUND' : entry.why}`)
  if (entry.ok) {
    const l = entry.labels[0]
    digest.push(`labeler=${l.labeler} brand=${l.brand} sections=${SECTIONS.filter((s) => l[s]).join(',')}`)
  }
  console.log(`drug ${id}: ${entry.ok ? 'FOUND via ' + via : entry.why}`)
}
fs.writeFileSync(path.join(ROOT, 'scripts', '_dec045_openfda_evidence.json'), JSON.stringify(results, null, 2), 'utf8')
fs.writeFileSync(path.join(ROOT, 'scripts', '_dec045_openfda_digest.txt'), digest.join('\n'), 'utf8')
console.log('saved openFDA evidence')
