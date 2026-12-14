// DEC-045 · 国内药品占位图补齐（博查付费搜索 images 结果）
// 合规说明：
//  - 博查 Web Search API 返回的电商公开商品包装图（京东/苏宁等），版权归原持有者
//  - Key 仅从 git 忽略的 backend/.run/dec044.env.json 读取，不落仓库/日志
//  - 搜索限速 1.2s、下载限速 400ms；magic bytes + 最小字节数校验
//  - 新图命名 cn-<id>.jpg，前端按前缀标注「博查检索公开商品图」，不冒充 DailyMed
// 用法：node scripts/dec045_fetch_cn_images.mjs [--retry] [--only 174,176]
// 产物：frontend/public/img/drugs/cn-<id>.jpg、scripts/_dec045_image_manifest.json、
//       scripts/_dec045_image_updates.sql

import fs from 'node:fs'
import path from 'node:path'

const ROOT = process.cwd()
const KEY = JSON.parse(fs.readFileSync(path.join(ROOT, 'backend', '.run', 'dec044.env.json'), 'utf8')).bochaKey
const IMG_DIR = path.join(ROOT, 'frontend', 'public', 'img', 'drugs')
const MANIFEST = path.join(ROOT, 'scripts', '_dec045_image_manifest.json')
const SQL_OUT = path.join(ROOT, 'scripts', '_dec045_image_updates.sql')
const RETRY = process.argv.includes('--retry')
const onlyArg = process.argv.find((a) => a.startsWith('--only'))
const ONLY = onlyArg ? new Set(process.argv[process.argv.indexOf(onlyArg) + 1].split(',').map(Number)) : null

const sleep = (ms) => new Promise((r) => setTimeout(r, ms))

// 37 个 CN SVG 占位药 + drug 211（无图）。query 带厂商/商品名提高命中准确率。
const TARGETS = [
  { id: 101, q: '阿莫西林颗粒 先声药业 再林 药品包装' },
  { id: 109, q: '头孢拉定胶囊 扬子江药业集团 国药准字H32020983' },
  { id: 111, q: '再奇 阿奇霉素颗粒 国药准字H10970130 湖北潜江制药' },
  { id: 112, q: '罗红霉素胶囊 扬子江药业 药品包装' },
  { id: 117, q: '诺氟沙星胶囊 哈药集团 药品包装' },
  { id: 120, q: '布洛芬缓释胶囊 芬必得 中美史克 药品包装' },
  { id: 122, q: '哈药集团 布洛芬颗粒 药盒' },
  { id: 130, q: '消炎痛 吲哚美辛肠溶片 信谊 25mg 100片 药瓶' },
  { id: 132, q: '尼美舒利颗粒 海南康芝 瑞芝清 药品包装' },
  { id: 134, q: '去痛片 东北制药集团沈阳第一制药有限公司 100片' },
  { id: 136, q: '洛赛克 奥美拉唑镁肠溶片 20mg 阿斯利康 药盒' },
  { id: 138, q: '泮托拉唑钠肠溶胶囊 杭州中美华东 泮立苏 药品包装' },
  { id: 139, q: '兰索拉唑肠溶片 天津武田 达克普隆 药品包装' },
  { id: 141, q: '多潘立酮片 吗丁啉 西安杨森 药品包装' },
  { id: 142, q: '枸橼酸莫沙必利片 加斯清 住友 药品包装' },
  { id: 143, q: '铝碳酸镁咀嚼片 达喜 拜耳 药品包装' },
  { id: 144, q: '蒙脱石散 思密达 博福益普生 药品包装' },
  { id: 147, q: '双歧杆菌三联活菌胶囊 培菲康 上海信谊 药品包装' },
  { id: 148, q: '复方甘草片 广州白云山光华制药 国药准字H44020984 100片' },
  { id: 149, q: '复方甘草口服溶液 上海美优制药 国药准字H31020828' },
  { id: 150, q: '急支糖浆 太极集团 药品包装' },
  { id: 151, q: '藿香正气水 太极集团四川南充制药 国药准字Z51022004 10ml' },
  { id: 152, q: '连花清瘟胶囊 以岭药业 药品包装' },
  { id: 155, q: '缬沙坦胶囊 代文 北京诺华 药品包装' },
  { id: 174, q: '沐舒坦 MUCOSOLVAN 盐酸氨溴索口服溶液 上海勃林格殷格翰' },
  { id: 176, q: '感康 复方氨酚烷胺片 12片 药盒' },
  { id: 177, q: '板蓝根颗粒 广州白云山 药品包装' },
  { id: 178, q: '小柴胡颗粒 广州白云山 药品包装' },
  { id: 179, q: '复方鲜竹沥液 江西民济 药品包装' },
  { id: 184, q: '优泌林R笔芯 重组人胰岛素注射液 短效 300IU' },
  { id: 190, q: '谷维素片 北京益民药业有限公司 药瓶 10mg 100片 包装' },
  { id: 191, q: '维生素B1片 华北制药 国药准字H13020415' },
  { id: 192, q: '维生素C片 东北制药 药品包装' },
  { id: 193, q: '甲钴胺片 弥可保 卫材 药品包装' },
  { id: 195, q: '丙戊酸钠片 0.2g 30片 药盒 国药准字' },
  { id: 198, q: '苯妥英钠片 上海信谊黄河制药 100mg 100片' },
  { id: 199, q: '复合维生素B片 天津力生 药品包装' },
  { id: 211, q: 'NetRemedies Allergy homeopathic remedy spray netremedies.com' }
]

async function bochaSearch(q) {
  const ctrl = new AbortController()
  const t = setTimeout(() => ctrl.abort(), 30000)
  try {
    const res = await fetch('https://api.bochaai.com/v1/web-search', {
      method: 'POST', signal: ctrl.signal,
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${KEY}` },
      body: JSON.stringify({ query: q, freshness: 'noLimit', summary: false, count: 10 })
    })
    const json = await res.json()
    if (json.code !== 200) return { error: `code ${json.code}: ${json.msg || ''}` }
    return { images: json.data?.images?.value || [] }
  } catch (e) {
    return { error: String(e) }
  } finally {
    clearTimeout(t)
  }
}

// 电商商品图优先（包装实拍概率高），排除明显无关 host
const PREFERRED = ['360buyimg.com', 'suning.cn', 'suning.com', 'jd.com', 'yaofangwang', 'jianke', '111.com', '1药网', '111img', '360jk', 'dayi.org']
const BAD_HOST = ['logo', 'icon', 'avatar', 'emoji', 'gstatic', 'wikimedia']

function rankImages(images) {
  return images
    .filter((im) => im.contentUrl && /^https?:/.test(im.contentUrl))
    .filter((im) => /\.(jpe?g|png)([?#]|$)/i.test(im.contentUrl) || /360buyimg|suning/.test(im.contentUrl))
    .filter((im) => !BAD_HOST.some((b) => im.contentUrl.toLowerCase().includes(b)))
    .map((im) => ({ ...im, score: PREFERRED.some((p) => im.contentUrl.includes(p)) ? 1 : 0 }))
    .sort((a, b) => b.score - a.score)
}

async function download(url, dest) {
  const ctrl = new AbortController()
  const t = setTimeout(() => ctrl.abort(), 30000)
  try {
    const res = await fetch(url, {
      signal: ctrl.signal,
      headers: { 'User-Agent': 'Mozilla/5.0 (YaoAnJian educational project)', Referer: new URL(url).origin + '/' }
    })
    if (!res.ok) return { ok: false, why: 'HTTP ' + res.status }
    const buf = Buffer.from(await res.arrayBuffer())
    if (buf.length < 8000) return { ok: false, why: `too small ${buf.length}B` }
    const isJpeg = buf[0] === 0xff && buf[1] === 0xd8
    const isPng = buf[0] === 0x89 && buf[1] === 0x50 && buf[2] === 0x4e && buf[3] === 0x47
    if (!isJpeg && !isPng) return { ok: false, why: 'not jpeg/png' }
    fs.writeFileSync(dest, buf)
    return { ok: true, bytes: buf.length, format: isJpeg ? 'jpeg' : 'png' }
  } catch (e) {
    return { ok: false, why: String(e) }
  } finally {
    clearTimeout(t)
  }
}

const manifest = fs.existsSync(MANIFEST) && !RETRY ? JSON.parse(fs.readFileSync(MANIFEST, 'utf8')) : { items: [] }
const done = new Set(manifest.items.filter((i) => i.ok).map((i) => i.id))

for (const target of TARGETS) {
  if (ONLY && !ONLY.has(target.id)) continue
  if (!ONLY && done.has(target.id)) { console.log(`drug ${target.id}: already ok, skip`); continue }
  const r = await bochaSearch(target.q)
  await sleep(1200)
  if (r.error) {
    manifest.items = manifest.items.filter((i) => i.id !== target.id)
    manifest.items.push({ id: target.id, query: target.q, ok: false, why: r.error })
    console.log(`drug ${target.id}: SEARCH ERROR ${r.error}`)
    continue
  }
  const candidates = rankImages(r.images)
  // --only 重抓时跳过已尝试过的 URL，避免反复命中同一张错图
  const prev = manifest.items.find((i) => i.id === target.id)
  const tried = new Set((prev?.attempts || []).map((a) => a.url))
  const fresh = ONLY ? candidates.filter((c) => !tried.has(c.contentUrl)) : candidates
  let saved = null
  const attempts = []
  for (const cand of fresh.slice(0, 6)) {
    const dest = path.join(IMG_DIR, `cn-${target.id}.jpg`)
    const d = await download(cand.contentUrl, dest)
    await sleep(400)
    attempts.push({ url: cand.contentUrl, hostPage: cand.hostPageUrl, ...d })
    if (d.ok) { saved = { url: cand.contentUrl, hostPage: cand.hostPageUrl, bytes: d.bytes, format: d.format }; break }
  }
  manifest.items = manifest.items.filter((i) => i.id !== target.id)
  if (!saved) {
    const stale = path.join(IMG_DIR, `cn-${target.id}.jpg`)
    if (fs.existsSync(stale)) fs.rmSync(stale)
  }
  manifest.items.push({
    id: target.id, query: target.q, ok: !!saved,
    file: saved ? `cn-${target.id}.jpg` : null,
    sourceUrl: saved?.url || null, hostPageUrl: saved?.hostPage || null,
    bytes: saved?.bytes || null, attempts: [...(prev?.attempts || []), ...attempts]
  })
  console.log(`drug ${target.id}: ${saved ? `OK ${saved.bytes}B <- ${new URL(saved.url).host}` : 'NO IMAGE (' + fresh.length + ' fresh candidates)'}`)
  fs.writeFileSync(MANIFEST, JSON.stringify(manifest, null, 2), 'utf8')
}

const okItems = manifest.items.filter((i) => i.ok)
const sql = ['-- DEC-045 国内药品图片补齐（博查检索公开商品图，来源见 _dec045_image_manifest.json）',
  ...okItems.map((i) => `UPDATE drug SET image_url='/img/drugs/${i.file}' WHERE drug_id=${i.id};`)].join('\n') + '\n'
fs.writeFileSync(SQL_OUT, sql, 'utf8')
fs.writeFileSync(MANIFEST, JSON.stringify(manifest, null, 2), 'utf8')
console.log(`\n完成：${okItems.length}/${TARGETS.length} 成功。SQL: ${SQL_OUT}`)
