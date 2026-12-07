// DEC-045 probe: does Bocha web-search return data.images? Dump structure only.
import fs from 'node:fs'
import path from 'node:path'

const ROOT = process.cwd()
const KEY = JSON.parse(fs.readFileSync(path.join(ROOT, 'backend', '.run', 'dec044.env.json'), 'utf8')).bochaKey

const res = await fetch('https://api.bochaai.com/v1/web-search', {
  method: 'POST',
  headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${KEY}` },
  body: JSON.stringify({ query: '连花清瘟胶囊 以岭 药品 包装 图片', freshness: 'noLimit', summary: true, count: 5 })
})
const json = await res.json()
const data = json.data || {}
console.log('code:', json.code, 'data keys:', Object.keys(data))
const images = data.images?.value || []
console.log('images count:', images.length)
if (images.length) {
  console.log('image[0] keys:', Object.keys(images[0]))
  for (const im of images.slice(0, 5)) {
    console.log(JSON.stringify({ name: im.name, contentUrl: im.contentUrl, hostPageUrl: im.hostPageUrl, width: im.width, height: im.height, encodingFormat: im.encodingFormat }))
  }
}
fs.writeFileSync(path.join(ROOT, 'scripts', '_dec045_image_probe.json'), JSON.stringify(json, null, 2), 'utf8')
