// DEC-044 知识丰富执行脚本（仅通过管理端 API 写数据，不改表结构）
// 前置：8080 后端运行中；scripts/dec044_knowledge_source.sql 已执行（新科普来源）
// 用法：node scripts/enrich_knowledge_2026.mjs
// 计划：scripts/_dec044_plan.json；结果：scripts/_dec044_enrich_result.json
// 幂等：成分按 standardName 去重、关联按 (drugId,ingredientId) 去重、
//       规则按 (ingredientId,allergenId) 去重、RAG 文档按标题去重。

import fs from 'node:fs'
import path from 'node:path'

const ROOT = process.cwd()
const BASE = 'http://localhost:8080'
const plan = JSON.parse(fs.readFileSync(path.join(ROOT, 'scripts', '_dec044_plan.json'), 'utf8'))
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
  if (!json || json.code !== 0) {
    throw new Error(`${method} ${url} -> ${res.status} ${JSON.stringify(json)?.slice(0, 300)}`)
  }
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

async function main() {
  await login()
  console.log('admin 登录成功')

  // 1. 成分：拉全量 → 幂等创建
  const ingredients = await pageAll('/api/admin/ingredients')
  const ingByName = new Map(ingredients.map((i) => [i.standardName, i.ingredientId]))
  for (const it of plan.newIngredients) {
    if (ingByName.has(it.n)) { record('ingredients', 'skipped', it.n); continue }
    try {
      const created = await api('POST', '/api/admin/ingredients', {
        standardName: it.n, englishName: it.en, ingredientType: it.t, recordStatus: 1
      })
      ingByName.set(it.n, created.ingredientId)
      record('ingredients', 'ok', `${it.n}#${created.ingredientId}`)
    } catch (e) { fail('ingredients', `${it.n}: ${e.message}`) }
  }
  console.log(`成分：新建 ${result.steps.ingredients?.ok || 0}，已存在跳过 ${result.steps.ingredients?.skipped || 0}`)

  // 2. 药品-成分关联（先查现有，跳过重复）
  for (const link of plan.drugLinks) {
    try {
      const existing = await api('GET', `/api/admin/drugs/${link.drugId}/ingredients`)
      const have = new Set(existing.map((e) => e.ingredientId))
      let sort = existing.length
      for (const item of link.items) {
        const ingId = ingByName.get(item.n)
        if (!ingId) { fail('drugLinks', `drug ${link.drugId} 成分未找到: ${item.n}`); continue }
        if (have.has(ingId)) { record('drugLinks', 'skipped', `${link.drugId}:${item.n}`); continue }
        try {
          await api('POST', `/api/admin/drugs/${link.drugId}/ingredients`, {
            ingredientId: ingId, ingredientRole: item.r, contentDesc: item.c || null, sortNo: ++sort
          })
          have.add(ingId)
          record('drugLinks', 'ok', `${link.drugId}:${item.n}(${item.r})`)
        } catch (e) { fail('drugLinks', `drug ${link.drugId} ${item.n}: ${e.message}`) }
      }
    } catch (e) { fail('drugLinks', `drug ${link.drugId} 查询现有成分失败: ${e.message}`) }
  }
  console.log(`药品成分关联：新建 ${result.steps.drugLinks?.ok || 0}，跳过 ${result.steps.drugLinks?.skipped || 0}`)

  // 3. 修复 drug 146 数据缺陷（GET 现值 → 只改 4 个字段）
  try {
    const fix = plan.drug146Fix
    const list = await api('GET', '/api/admin/drugs?keyword=' + encodeURIComponent('开塞露') + '&page=1&size=20')
    const cur = (list.items || []).find((d) => d.drugId === fix.drugId)
    if (!cur) throw new Error('未找到 drug 146')
    const body = {
      genericName: cur.genericName, brandName: cur.brandName, fullName: cur.fullName,
      englishName: cur.englishName, manufacturer: cur.manufacturer, approvalNo: cur.approvalNo,
      dosageForm: cur.dosageForm, strength: cur.strength, imageUrl: cur.imageUrl,
      usageDosage: fix.usageDosage, indications: fix.indications,
      contraindications: fix.contraindications, adverseReactions: fix.adverseReactions,
      storage: cur.storage, regionCode: cur.regionCode, labelVersion: cur.labelVersion,
      drugStatus: cur.drugStatus
    }
    await api('PUT', `/api/admin/drugs/${fix.drugId}`, body)
    record('drug146Fix', 'ok', '已修复适应症/用法用量/禁忌/不良反应')
    console.log('drug 146 开塞露数据缺陷已修复')
  } catch (e) { fail('drug146Fix', e.message) }

  // 4. 规则：批准既有 PENDING DIRECT + 新建规则
  const rules = await pageAll('/api/admin/rules')
  const ruleByPair = new Map(rules.map((r) => [`${r.ingredientId}:${r.allergenId}`, r]))
  for (const rid of plan.approveRelationIds) {
    const r = rules.find((x) => x.relationId === rid)
    if (!r) { fail('approveRules', `relation ${rid} 不存在`); continue }
    if (r.reviewStatus === 'APPROVED') { record('approveRules', 'skipped', String(rid)); continue }
    try {
      await api('PUT', `/api/admin/rules/${rid}/review`, {
        reviewStatus: 'APPROVED', changeReason: plan.reviewComment
      })
      record('approveRules', 'ok', `${rid}:${r.ingredientName}->${r.allergenName}`)
    } catch (e) { fail('approveRules', `relation ${rid}: ${e.message}`) }
  }
  console.log(`既有规则批准：${result.steps.approveRules?.ok || 0}，跳过 ${result.steps.approveRules?.skipped || 0}`)

  for (const nr of plan.newRules) {
    const ingId = ingByName.get(nr.n)
    if (!ingId) { fail('newRules', `成分未找到: ${nr.n}`); continue }
    const key = `${ingId}:${nr.allergenId}`
    let rel = ruleByPair.get(key)
    try {
      if (!rel) {
        rel = await api('POST', '/api/admin/rules', {
          ingredientId: ingId, allergenId: nr.allergenId, matchType: nr.matchType,
          riskLevel: nr.riskLevel, matchBasis: nr.basis, sourceId: nr.sourceId
        })
        ruleByPair.set(key, rel)
        record('newRules', 'ok', `${nr.n}->allergen${nr.allergenId}(${nr.matchType})`)
      } else {
        record('newRules', 'skipped', `${nr.n}->allergen${nr.allergenId} 已存在#${rel.relationId}`)
      }
      if (nr.approve && rel.reviewStatus !== 'APPROVED') {
        await api('PUT', `/api/admin/rules/${rel.relationId}/review`, {
          reviewStatus: 'APPROVED', changeReason: plan.reviewComment
        })
        record('approveNewRules', 'ok', `${rel.relationId}:${nr.n}`)
      }
    } catch (e) { fail('newRules', `${nr.n}: ${e.message}`) }
  }
  console.log(`新建规则：${result.steps.newRules?.ok || 0}，其中批准 ${result.steps.approveNewRules?.ok || 0}`)

  // 5. RAG 科普文档上传 + 审核
  const sources = await api('GET', '/api/admin/rag/sources')
  const src = sources.find((s) => s.sourceName === plan.ragSource.sourceName)
  if (!src) {
    fail('ragDocs', '新科普来源不存在，请先执行 scripts/dec044_knowledge_source.sql')
  } else {
    const docs = await pageAll('/api/admin/rag/documents')
    const docByTitle = new Map(docs.map((d) => [d.documentTitle, d]))
    for (const doc of plan.ragDocs) {
      const file = path.join(ROOT, 'scripts', 'knowledge-2026', doc.file)
      try {
        const rawText = fs.readFileSync(file, 'utf8')
        let detail = docByTitle.get(doc.title)
        if (!detail) {
          const form = new FormData()
          form.append('documentTitle', doc.title)
          form.append('sourceId', String(src.sourceId))
          form.append('docType', doc.docType)
          form.append('publishDate', '2026-12-05')
          form.append('version', '1.0')
          form.append('rawText', rawText)
          const uploaded = await api('POST', '/api/admin/rag/documents', form, true)
          detail = uploaded.summary
          record('ragUpload', 'ok', `${doc.title}#${detail.documentId}`)
        } else {
          record('ragUpload', 'skipped', doc.title)
        }
        if (detail.reviewStatus !== 'APPROVED') {
          await api('PUT', `/api/admin/rag/documents/${detail.documentId}/review`, {
            reviewStatus: 'APPROVED',
            comment: '依据公开权威资料整理撰写（来源见文末参考），经用户授权（DEC-044）由管理员审核通过。'
          })
          record('ragApprove', 'ok', doc.title)
        } else {
          record('ragApprove', 'skipped', doc.title)
        }
      } catch (e) { fail('ragDocs', `${doc.file}: ${e.message}`) }
    }
    console.log(`RAG 上传：${result.steps.ragUpload?.ok || 0}，批准：${result.steps.ragApprove?.ok || 0}`)
  }

  result.finishedAt = new Date().toISOString()
  fs.writeFileSync(path.join(ROOT, 'scripts', '_dec044_enrich_result.json'), JSON.stringify(result, null, 2), 'utf8')
  const totalFail = result.failures.length
  console.log(`\n完成。失败 ${totalFail} 项${totalFail ? '（详见 _dec044_enrich_result.json）' : ''}`)
  if (totalFail) process.exitCode = 1
}

main().catch((e) => { console.error('执行中断:', e); process.exit(1) })
