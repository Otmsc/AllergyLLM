// DEC-044 博查检索核验：复方制剂与中成药成分（权威说明书来源核对）
// Key 仅从 git 忽略的 backend/.run/dec044.env.json 读取；限速 1.2s；结果存 JSON 供人工核对
// 用法：node scripts/dec044_bocha_probe.mjs
import fs from 'node:fs'
import path from 'node:path'

const ROOT = process.cwd()
const KEY = JSON.parse(fs.readFileSync(path.join(ROOT, 'backend', '.run', 'dec044.env.json'), 'utf8')).bochaKey
const OUT = path.join(ROOT, 'scripts', '_dec044_bocha_results.json')
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))

const QUERIES = [
  { id: 134, q: '去痛片 说明书 成份 氨基比林 非那西丁 咖啡因 苯巴比妥' },
  { id: 147, q: '双歧杆菌三联活菌胶囊 培菲康 说明书 成份 长型双歧杆菌 嗜酸乳杆菌 粪肠球菌' },
  { id: 148, q: '复方甘草片 说明书 成份 甘草浸膏粉 阿片粉 樟脑 八角茴香油 苯甲酸钠' },
  { id: 149, q: '复方甘草口服溶液 说明书 成份 甘草流浸膏 复方樟脑酊 愈创木酚甘油醚' },
  { id: 150, q: '急支糖浆 说明书 成份 鱼腥草 金荞麦 四季青 麻黄 紫菀 前胡' },
  { id: 151, q: '藿香正气水 说明书 成份 广藿香油 紫苏叶油 白芷 苍术 厚朴 半夏' },
  { id: 152, q: '连花清瘟胶囊 说明书 成份 连翘 金银花 炙麻黄 苦杏仁 石膏 板蓝根' },
  { id: 175, q: '右美沙芬愈创甘油醚糖浆 说明书 成份 氢溴酸右美沙芬 愈创木酚甘油醚' },
  { id: 176, q: '复方氨酚烷胺片 感康 说明书 成份 对乙酰氨基酚 盐酸金刚烷胺 马来酸氯苯那敏 人工牛黄 咖啡因' },
  { id: 177, q: '板蓝根颗粒 说明书 成份 板蓝根 辅料 蔗糖 糊精' },
  { id: 178, q: '小柴胡颗粒 说明书 成份 柴胡 黄芩 党参 姜半夏 甘草 生姜 大枣' },
  { id: 179, q: '复方鲜竹沥液 说明书 成份 鲜竹沥 鱼腥草 生半夏 生姜 枇杷叶 桔梗 薄荷素油' },
  { id: 199, q: '复合维生素B片 说明书 成份 维生素B1 维生素B2 维生素B6 烟酰胺 泛酸钙' },
  { id: 146, q: '开塞露 含甘油 说明书 成份 甘油 山梨醇 硫酸镁' }
]

async function search(q) {
  const ctrl = new AbortController()
  const t = setTimeout(() => ctrl.abort(), 30000)
  try {
    const res = await fetch('https://api.bochaai.com/v1/web-search', {
      method: 'POST',
      signal: ctrl.signal,
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${KEY}` },
      body: JSON.stringify({ query: q, freshness: 'noLimit', summary: true, count: 8 })
    })
    const json = await res.json()
    if (json.code !== 200) return { error: json.code, msg: json.msg }
    const pages = json.data?.webPages?.value || []
    return {
      pages: pages.map((p) => ({
        name: p.name, url: p.url, siteName: p.siteName,
        snippet: p.snippet, summary: p.summary
      }))
    }
  } catch (e) {
    return { error: String(e) }
  } finally {
    clearTimeout(t)
  }
}

const results = []
for (const item of QUERIES) {
  const r = await search(item.q)
  results.push({ drugId: item.id, query: item.q, ...r })
  console.log(`drug ${item.id}: ${r.error ? 'ERROR ' + r.error : (r.pages?.length || 0) + ' pages'}`)
  await sleep(1200)
}
fs.writeFileSync(OUT, JSON.stringify(results, null, 2), 'utf8')
console.log('saved:', OUT)
