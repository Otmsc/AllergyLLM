// DEC-045 图片收尾：删除人工复核判错/无可靠来源的图，重生成仅含通过项的 SQL。
import fs from 'node:fs'
import path from 'node:path'

const ROOT = path.resolve(import.meta.dirname, '..')
const MANIFEST = path.join(ROOT, 'scripts', '_dec045_image_manifest.json')
const SQL_OUT = path.join(ROOT, 'scripts', '_dec045_image_updates.sql')

const REJECT = {
  111: '最后一轮无新候选，未获得湖北潜江制药再奇阿奇霉素颗粒可靠商品图',
  134: '末轮候选为赤峰赛特莱去痛片(H15020127)，与库内东北制药集团沈阳第一制药厂商不符',
  148: '末轮候选为99医药招商网“暂无图片”占位，非真实商品图',
  149: '末轮候选为招标网站广告图，非上海美优复方甘草口服溶液商品图',
  184: '多轮均为优泌林NPH/70-30/注射笔错图，无准确优泌林R(常规)商品图',
  190: '末轮候选为广东恒健谷维素片，与库内北京益民药业厂商不符',
  179: '图为江西南昌济生制药复方鲜竹沥液(Z36020364)，与库内江西民济厂商不符',
  191: '多轮无华北制药维生素B1片(H13020415)可靠商品图',
  195: '库内“赛诺菲普通片0.2g*30片”组合市场不存在(赛诺菲在华仅缓释片I与口服溶液)，保留占位',
  198: '多轮无上海信谊黄河苯妥英钠片100mg可靠商品图(曾误抓化学结构式)',
  211: 'Net Remedies Allergy 顺势疗法产品无可靠商品图(曾误抓幻灯片)'
}

const manifest = JSON.parse(fs.readFileSync(MANIFEST, 'utf8'))
for (const [idStr, why] of Object.entries(REJECT)) {
  const id = Number(idStr)
  const file = path.join(ROOT, 'frontend', 'public', 'img', 'drugs', `cn-${id}.jpg`)
  if (fs.existsSync(file)) { fs.rmSync(file); console.log(`deleted cn-${id}.jpg`) }
  const item = manifest.items.find((i) => i.id === id)
  if (item) { item.ok = false; item.why = why; delete item.file }
  else manifest.items.push({ id, ok: false, why })
}
manifest.items.sort((a, b) => a.id - b.id)
fs.writeFileSync(MANIFEST, JSON.stringify(manifest, null, 2), 'utf8')

const okItems = manifest.items.filter((i) => i.ok && fs.existsSync(path.join(ROOT, 'frontend', 'public', 'img', 'drugs', i.file)))
const sql = ['-- DEC-045 国内药品图片补齐（博查检索公开商品图，来源见 _dec045_image_manifest.json）',
  ...okItems.map((i) => `UPDATE drug SET image_url='/img/drugs/${i.file}' WHERE drug_id=${i.id};`)].join('\n') + '\n'
fs.writeFileSync(SQL_OUT, sql, 'utf8')
console.log(`final OK images: ${okItems.length} -> ${okItems.map((i) => i.id).join(',')}`)
