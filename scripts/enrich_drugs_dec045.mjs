// DEC-045 药品字段补全执行脚本（仅通过管理端 API 写数据）
// 前置：8080 后端运行中。证据：_dec045_text_digest.txt / _dec045_storage_digest.txt（CN 1/2/3/184）、
//       _dec045_openfda_evidence.json + _dec045_openfda_fix.json（US 药，openFDA 官方标签）。
// 原则：只补空字段（184 英文名除外，修正为准确名称）；不编造；厂商不匹配的标签不采用。
// 用法：node scripts/enrich_drugs_dec045.mjs
// 结果：scripts/_dec045_enrich_result.json
import fs from 'node:fs'
import path from 'node:path'

const ROOT = process.cwd()
const BASE = 'http://localhost:8080'
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
const result = { startedAt: new Date().toISOString(), steps: {}, failures: [] }
let token = ''

async function api(method, url, body, isForm = false) {
  const headers = { Authorization: `Bearer ${token}` }
  let payload
  if (body !== undefined) {
    if (isForm) payload = body
    else { headers['Content-Type'] = 'application/json'; payload = JSON.stringify(body) }
  }
  const res = await fetch(BASE + url, { method, headers, body: payload })
  const json = await res.json().catch(() => null)
  if (!json || json.code !== 0) throw new Error(`${method} ${url} -> ${res.status} ${JSON.stringify(json)?.slice(0, 300)}`)
  await sleep(120)
  return json.data
}

async function login() {
  const res = await fetch(BASE + '/api/auth/login', {
    method: 'POST', headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username: 'admin', password: '123456' })
  })
  const json = await res.json()
  if (json.code !== 0) throw new Error('admin 登录失败: ' + JSON.stringify(json))
  token = json.data.token
}

async function pageAll(url) {
  const items = []
  for (let page = 1; page <= 50; page++) {
    const sep = url.includes('?') ? '&' : '?'
    const data = await api('GET', `${url}${sep}page=${page}&size=200`)
    items.push(...(data.items || []))
    if (items.length >= data.total || !(data.items || []).length) break
  }
  return items
}

function record(step, ok, detail) {
  result.steps[step] = result.steps[step] || { ok: 0, skipped: 0, failed: 0, details: [] }
  result.steps[step][ok]++
  if (detail) result.steps[step].details.push(detail)
}
function fail(step, msg) {
  result.steps[step] = result.steps[step] || { ok: 0, skipped: 0, failed: 0, details: [] }
  result.steps[step].failed++
  result.failures.push({ step, msg })
  console.error(`[FAIL][${step}] ${msg}`)
}

const empty = (v) => v === null || v === undefined || String(v).trim() === ''
const joinSec = (v) => Array.isArray(v) ? v.join('\n') : (v || null)
const norm = (s) => String(s || '').toLowerCase().replace(/[^a-z0-9]/g, '')

// ---- CN 演示药 1/2/3/184：文本依据见 scripts/_dec045_text_digest.txt 与 _dec045_storage_digest.txt ----
const CN_PATCH = {
  1: {
    englishName: 'Amoxicillin Capsules',
    usageDosage: '口服。成人一次0.5g（0.25g规格为2粒），每6~8小时1次，一日剂量不超过4g。小儿一日剂量按体重20~40mg/kg，每8小时1次；3个月以下婴儿一日剂量按体重30mg/kg，每12小时1次。老年人和肾功能严重损害者可能须调整剂量。疗程较长者应检查肝、肾功能和血常规。',
    indications: '用于敏感菌所致的咽炎、扁桃体炎、中耳炎、急慢性支气管炎等呼吸道感染，膀胱炎、肾盂肾炎、附件炎等泌尿生殖道感染，以及疖等皮肤软组织感染；亦用于幽门螺杆菌感染的联合治疗。',
    contraindications: '对青霉素类药物过敏者及青霉素皮试阳性者禁用。用药前必须详细询问药物过敏史并作青霉素皮肤试验。传染性单核细胞增多症患者应用本品易发生皮疹，应避免使用。有哮喘、枯草热等过敏性疾病史者慎用；与头孢菌素类存在交叉过敏性。',
    adverseReactions: '胃肠道反应：恶心、呕吐、腹泻、伪膜性肠炎等。过敏反应：皮疹、药热、哮喘等；偶可引起过敏性休克，尤多见于有青霉素或头孢菌素过敏史者，一旦发生应就地抢救。血液系统：贫血、血小板减少、嗜酸性粒细胞增多。血清转氨酶可轻度升高。长期应用可致念珠菌或耐药菌引起的二重感染。偶见兴奋、焦虑、失眠、眩晕等中枢神经系统症状。',
    storage: '遮光，密封保存。'
  },
  2: {
    englishName: 'Cefixime Tablets',
    usageDosage: '口服。成人和体重30公斤以上的儿童：一次50~100mg，一日2次；可根据年龄、体重、症状适当增减，重症可增至一次200mg，一日2次。小儿：一次按体重1.5~3mg/kg，一日2次；重症可增至一次6mg/kg，一日2次。或遵医嘱。治疗化脓性链球菌感染疗程至少需10天。',
    indications: '适用于对头孢克肟敏感的链球菌属（肠球菌除外）、肺炎球菌、淋球菌、卡他布兰汉球菌、大肠杆菌、克雷伯杆菌属、沙雷菌属、变形杆菌属、流感杆菌等引起的感染：支气管炎、支气管扩张合并感染、慢性呼吸道疾患继发感染、肺炎、肾盂肾炎、膀胱炎、淋菌性尿道炎、胆囊炎、胆管炎、猩红热、中耳炎、副鼻窦炎。',
    contraindications: '对本品或头孢菌素类抗菌素有过敏史者禁用。对青霉素类药物有过敏史者慎用；既往有青霉素过敏性休克史者慎用本品，因亦有发生过敏性休克的可能。肠炎患者慎用，6个月以下儿童不宜应用；严重肾功能障碍患者慎用并须调整给药剂量。',
    adverseReactions: '主要为腹泻等消化道反应（约0.87%）、皮疹等皮肤症状（约0.23%）、临床检查值异常（GPT升高0.61%、GOT升高0.45%、嗜酸性粒细胞增多0.20%）等。少见荨麻疹、发热、浮肿、瘙痒，偶见黄疸、口腔溃疡。由于有可能出现休克，给药前应充分询问病史。',
    storage: '遮光，密封，在阴凉（避光并不超过20℃）干燥处保存。'
  },
  3: {
    englishName: 'Ibuprofen Sustained-release Capsules',
    usageDosage: '口服。成人及12岁以上儿童：一次1粒，一日2次（早、晚各一次）。必须整粒吞服，不得打开或溶解后服用。儿童用量请咨询医师或药师。本品为对症治疗药，用于止痛不得超过5天，用于解热不得超过3天；症状不缓解请咨询医师或药师。',
    indications: '用于缓解轻至中度疼痛，如关节痛、肌肉痛、神经痛、头痛、偏头痛、牙痛、痛经；也用于普通感冒或流行性感冒引起的发热。',
    contraindications: '对本品及其他非甾体抗炎药过敏者禁用；孕妇及哺乳期妇女禁用；对阿司匹林过敏的哮喘患者（服用阿司匹林或其他非甾体抗炎药诱发哮喘、鼻炎或荨麻疹者）禁用；活动期消化道溃疡患者禁用；严重肝肾功能不全或严重心力衰竭者禁用。正在服用其他含布洛芬或其他非甾体抗炎药的药品（包括某些复方抗感冒药）者禁用。',
    adverseReactions: '少数病人可出现恶心、呕吐、腹痛、腹泻、便秘、胃烧灼感或轻度消化不良、胃肠道溃疡及出血、转氨酶升高、头痛、头晕、耳鸣、视力模糊、精神紧张、嗜睡、下肢水肿或体重骤增。罕见皮疹、荨麻疹、瘙痒；极罕见严重皮肤过敏反应（剥脱性皮炎、Stevens-Johnson综合征、多形性红斑等）。罕见过敏性肾炎、膀胱炎、肾病综合征、肾乳头坏死或肾功能衰竭，尤其见于长期使用者。',
    storage: '密封保存。'
  },
  184: {
    englishName: 'Recombinant Human Insulin Injection',
    forceEnglishName: true,
    usageDosage: '本品按优泌林R（常规型/短效，无色澄明液体）整理。剂量由临床医生根据患者实际需求个体化确定。应采用皮下注射给药；虽不推荐但也可肌肉注射；常规型制剂亦可采用静脉注射方式给药（须在医疗监护下进行；中效与预混型不可静注）。皮下注射部位选择上臂、大腿、臀部或腹部，应轮换使用，同一部位每月注射不超过一次。注射时确保未刺穿血管，注射后不得揉搓注射部位。仅在溶液澄清、无色、无可见固体颗粒时使用。笔芯不得与其他胰岛素产品混合，不可重复灌装；针头严禁重复使用或与他人合用。',
    indications: '适用于需要采用胰岛素来维持血糖水平的糖尿病患者的治疗，也适用于糖尿病患者的早期治疗以及妊娠期间糖尿病患者的治疗。',
    contraindications: '低血糖时禁用。对本品任何组成成份过敏者禁用。更换胰岛素制剂类型或生产厂商应在严格医疗监控下进行。',
    adverseReactions: '低血糖（胰岛素反应）是最常见的不良反应，严重低血糖可导致神志不清甚至死亡。注射部位可出现红肿、瘙痒等局部过敏反应，多在数天或数周内自行消失；偶见过敏反应和脂肪萎缩。低血糖可影响驾驶和机械操作能力。',
    storage: '未开封：2~8℃冷藏保存，避光，避免冰冻，冻结后不可再用。启用（安装到注射笔）后：室温（不超过25~30℃）保存约4周（28天），避免受热和阳光照射。具体以产品随附说明书为准。'
  },
  179: {
    englishName: 'Fufang Xianzhuli Ye'
  }
}

// ---- US 药：openFDA 官方标签 ----
const evidence = JSON.parse(fs.readFileSync(path.join(ROOT, 'scripts', '_dec045_openfda_evidence.json'), 'utf8'))
const fix = JSON.parse(fs.readFileSync(path.join(ROOT, 'scripts', '_dec045_openfda_fix.json'), 'utf8'))

function normalizeRaw(r) {
  return {
    brand: r.openfda?.brand_name?.[0], generic: r.openfda?.generic_name?.[0],
    labeler: r.openfda?.manufacturer_name?.[0], effectiveTime: r.effective_time,
    activeIngredients: joinSec(r.active_ingredient), purpose: joinSec(r.purpose),
    indications_and_usage: joinSec(r.indications_and_usage),
    dosage_and_administration: joinSec(r.dosage_and_administration),
    storage_and_handling: joinSec(r.storage_and_handling),
    warnings: joinSec(r.warnings),
    contraindications: joinSec(r.contraindications),
    adverse_reactions: joinSec(r.adverse_reactions)
  }
}

function pickLabel(drug) {
  if (drug.drugId === 6) return normalizeRaw(fix.drug6.find((r) => r.openfda?.brand_name?.[0] === 'Ibuprofen'))
  if (drug.drugId === 211) return normalizeRaw(fix.drug211[0])
  const entry = evidence.find((e) => e.drugId === drug.drugId)
  if (!entry || !entry.ok) return null
  const want = norm(drug.manufacturer)
  return (entry.labels || []).find((l) => norm(l.labeler) === want) || null
}

function extractStrength(label) {
  const text = joinSec(label.activeIngredients) || ''
  const matches = [...text.matchAll(/(\d+(?:\.\d+)?)\s*(mg|mcg|g|iu|%)(?![a-z])/gi)]
  const uniq = [...new Set(matches.map((m) => `${m[1]} ${m[2].toLowerCase()}`))]
  return uniq.length === 1 ? uniq[0] : null
}

const HOMEOPATH_NOTE = '[Homeopathic product. Indications below are per manufacturer labeling based on traditional homeopathic practice; not evaluated by the FDA.] '

async function main() {
  await login()
  console.log('admin 登录成功')
  const drugs = await pageAll('/api/admin/drugs')
  const byId = new Map(drugs.map((d) => [d.drugId, d]))
  console.log(`药品总数 ${drugs.length}`)

  async function patchDrug(id, patch, step) {
    const cur = byId.get(id)
    if (!cur) { fail(step, `drug ${id} 不存在`); return }
    const body = {
      genericName: cur.genericName, brandName: cur.brandName, fullName: cur.fullName,
      englishName: cur.englishName, manufacturer: cur.manufacturer, approvalNo: cur.approvalNo,
      dosageForm: cur.dosageForm, strength: cur.strength, imageUrl: cur.imageUrl,
      usageDosage: cur.usageDosage, indications: cur.indications,
      contraindications: cur.contraindications, adverseReactions: cur.adverseReactions,
      storage: cur.storage, regionCode: cur.regionCode, labelVersion: cur.labelVersion,
      drugStatus: cur.drugStatus
    }
    const changed = []
    for (const [k, v] of Object.entries(patch)) {
      if (k === 'forceEnglishName') continue
      if (empty(v)) continue
      if (empty(body[k]) || (k === 'englishName' && patch.forceEnglishName)) {
        body[k] = String(v).slice(0, k === 'englishName' ? 150 : (k === 'strength' ? 100 : (k === 'labelVersion' ? 50 : 60000)))
        changed.push(k)
      }
    }
    if (!changed.length) { record(step, 'skipped', String(id)); return }
    try {
      await api('PUT', `/api/admin/drugs/${id}`, body)
      record(step, 'ok', `${id}: ${changed.join(',')}`)
    } catch (e) { fail(step, `${id}: ${e.message}`) }
  }

  // 1. CN 演示药
  for (const [id, patch] of Object.entries(CN_PATCH)) await patchDrug(Number(id), patch, 'cnDrugs')
  console.log(`CN 药补全：ok ${result.steps.cnDrugs?.ok || 0}，skip ${result.steps.cnDrugs?.skipped || 0}`)

  // 2. US 药（openFDA）
  const usDrugs = drugs.filter((d) => d.regionCode === 'US')
  for (const d of usDrugs) {
    const label = pickLabel(d)
    if (!label) { fail('usDrugs', `${d.drugId} ${d.brandName}: 无厂商匹配的 openFDA 标签`); continue }
    let indications = joinSec(label.indications_and_usage)
    const homeoText = `${label.purpose || ''} ${label.activeIngredients || ''} ${indications || ''}`
    if (/homeopath/i.test(homeoText) && !/not (been )?evaluated|not accepted medical evidence/i.test(indications || '')) {
      indications = HOMEOPATH_NOTE + (indications || '')
    }
    const contraindications = joinSec(label.contraindications) ||
      (label.warnings ? '[FDA label Warnings section, includes do-not-use / allergy information]\n' + joinSec(label.warnings) : null)
    await patchDrug(d.drugId, {
      englishName: label.brand,
      usageDosage: joinSec(label.dosage_and_administration),
      indications,
      contraindications,
      adverseReactions: joinSec(label.adverse_reactions),
      storage: joinSec(label.storage_and_handling),
      strength: extractStrength(label),
      labelVersion: label.effectiveTime ? `openFDA ${label.effectiveTime}` : null
    }, 'usDrugs')
  }
  console.log(`US 药补全：ok ${result.steps.usDrugs?.ok || 0}，skip ${result.steps.usDrugs?.skipped || 0}，fail ${result.steps.usDrugs?.failed || 0}`)

  // 3. CN 四药新版说明书 RAG 文档上传 + 审核（来源 29 药品说明书公开资料）
  const docs = await pageAll('/api/admin/rag/documents')
  const docByTitle = new Map(docs.map((d) => [d.documentTitle, d]))
  const RAG_DOCS = [
    { drugId: 1, file: 'drug1-amoxicillin.md', title: '阿莫西林胶囊（0.25g）说明书要点（2026-12补全版）' },
    { drugId: 2, file: 'drug2-cefixime.md', title: '头孢克肟片（0.1g）说明书要点（2026-12补全版）' },
    { drugId: 3, file: 'drug3-ibuprofen-sr.md', title: '布洛芬缓释胶囊（芬必得0.3g）说明书要点（2026-12补全版）' },
    { drugId: 184, file: 'drug184-humulin-r.md', title: '重组人胰岛素注射液（优泌林R常规型）说明书要点（2026-12补全版）' }
  ]
  for (const doc of RAG_DOCS) {
    try {
      const rawText = fs.readFileSync(path.join(ROOT, 'scripts', 'dec045-labels', doc.file), 'utf8')
      let detail = docByTitle.get(doc.title)
      if (!detail) {
        const form = new FormData()
        form.append('documentTitle', doc.title)
        form.append('sourceId', '29')
        form.append('docType', 'DRUG_LABEL')
        form.append('applicableDrugId', String(doc.drugId))
        form.append('publishDate', '2026-12-05')
        form.append('version', '2.0')
        form.append('rawText', rawText)
        const uploaded = await api('POST', '/api/admin/rag/documents', form, true)
        detail = uploaded.summary || uploaded
        record('ragUpload', 'ok', `${doc.title}#${detail.documentId}`)
      } else record('ragUpload', 'skipped', doc.title)
      if (detail.reviewStatus !== 'APPROVED') {
        await api('PUT', `/api/admin/rag/documents/${detail.documentId}/review`, {
          reviewStatus: 'APPROVED',
          comment: '依据博查多源公开说明书资料整理（来源见文末参考），经用户授权（DEC-045）由管理员审核通过。'
        })
        record('ragApprove', 'ok', doc.title)
      } else record('ragApprove', 'skipped', doc.title)
    } catch (e) { fail('ragDocs', `${doc.file}: ${e.message}`) }
  }
  console.log(`RAG 上传：ok ${result.steps.ragUpload?.ok || 0}，批准 ${result.steps.ragApprove?.ok || 0}`)

  result.finishedAt = new Date().toISOString()
  fs.writeFileSync(path.join(ROOT, 'scripts', '_dec045_enrich_result.json'), JSON.stringify(result, null, 2), 'utf8')
  console.log(`\n完成。失败 ${result.failures.length} 项${result.failures.length ? '（详见 _dec045_enrich_result.json）' : ''}`)
  if (result.failures.length) process.exitCode = 1
}

main().catch((e) => { console.error('执行中断:', e); process.exit(1) })
