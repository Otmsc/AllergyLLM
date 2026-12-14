// DEC-045: 重查 openFDA，修正 drug 6 / 211 的品牌-厂商错配证据。
import fs from 'node:fs'

async function q(name, search) {
  const r = await fetch('https://api.fda.gov/drug/label.json?search=' + encodeURIComponent(search) + '&limit=5')
  if (!r.ok) { console.log(name, 'HTTP', r.status); return null }
  const j = await r.json()
  console.log(name, 'results', j.results.length)
  for (const x of j.results) {
    console.log(' -', x.openfda?.brand_name?.[0], '|', x.openfda?.manufacturer_name?.[0], '|',
      Object.keys(x).filter((k) => !['openfda', 'spl_id', 'setId', 'id', 'version', 'effective_time', 'spl_set_id'].includes(k)).join(','))
  }
  return j.results
}

const drug6 = await q('drug6', 'openfda.brand_name:"ibuprofen" AND openfda.manufacturer_name:"Aurobindo"')
const drug211 = await q('drug211', 'openfda.brand_name:"allergy" AND openfda.manufacturer_name:"Remedies"')
fs.writeFileSync('scripts/_dec045_openfda_fix.json', JSON.stringify({ drug6, drug211 }, null, 2))
