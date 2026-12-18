// 生成手绘风格 Chen 记法 ER 图（docs/design/ER_DIAGRAM.drawio，7 页）。
// 输入：backend/.run/er-old-pages.json（DEC-046 旧图几何）、backend/.run/er-columns.txt（information_schema 字段导出）。
// 页面：1-3 模块联系图（去标题/图例/注释）；4 全库总览（40 实体合并去重）；5-7 实体-属性图（410 字段椭圆，主键下划线）。
// 用法：node scripts/generate_er_drawio.mjs
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const readText = (p) => fs.readFileSync(path.join(root, p), 'utf8').replace(/^\uFEFF/, '');
const oldPages = JSON.parse(readText('backend/.run/er-old-pages.json'));

// V010 ai_llm_usage（DEC-069）：无外键约束（conversation_id/user_id 为逻辑关联），按无外键实体独立绘制
if (!oldPages[2].cells.some((c) => c.id === 'n65')) {
  oldPages[2].cells.push({ id: 'n65', value: 'LLM用量表', style: 'rounded=0;whiteSpace=wrap;html=1;', vertex: '1', edge: null, source: null, target: null, parent: '1', gx: '1180', gy: '100', gw: '120', gh: '60', grel: null });
}
// V011 user_consent / family_invitation（DEC-076）：独立第 8 页（核心治理扩展），
// 跨块外键联系（sys_user/user_profile）由总览页避障路由自动走走廊，不破坏既有 1-3 页布局。
const govPageCells = [
  { id: 'n200', value: '用户同意记录表', style: 'rounded=0;whiteSpace=wrap;html=1;', vertex: '1', edge: null, source: null, target: null, parent: '1', gx: '40', gy: '100', gw: '120', gh: '60', grel: null },
  { id: 'n201', value: '家属邀请表', style: 'rounded=0;whiteSpace=wrap;html=1;', vertex: '1', edge: null, source: null, target: null, parent: '1', gx: '420', gy: '100', gw: '120', gh: '60', grel: null },
  { id: 'n202', value: '同意主体', style: 'rhombus;whiteSpace=wrap;html=1;shapeInside=1;', vertex: '1', edge: null, source: null, target: null, parent: '1', gx: '240', gy: '90', gw: '80', gh: '80', grel: null },
  { id: 'n203', value: '邀请发出人', style: 'rhombus;whiteSpace=wrap;html=1;shapeInside=1;', vertex: '1', edge: null, source: null, target: null, parent: '1', gx: '620', gy: '90', gw: '80', gh: '80', grel: null },
  { id: 'n204', value: '邀请档案', style: 'rhombus;whiteSpace=wrap;html=1;shapeInside=1;', vertex: '1', edge: null, source: null, target: null, parent: '1', gx: '820', gy: '90', gw: '80', gh: '80', grel: null },
  { id: 'n205', value: null, style: 'endArrow=none;html=1;rounded=0;', vertex: null, edge: '1', source: 'n2', target: 'n202', parent: '1', gx: null, gy: null, gw: null, gh: null, grel: '1' },
  { id: 'n206', value: null, style: 'endArrow=none;html=1;rounded=0;', vertex: null, edge: '1', source: 'n202', target: 'n200', parent: '1', gx: null, gy: null, gw: null, gh: null, grel: '1' },
  { id: 'n207', value: null, style: 'endArrow=none;html=1;rounded=0;', vertex: null, edge: '1', source: 'n2', target: 'n203', parent: '1', gx: null, gy: null, gw: null, gh: null, grel: '1' },
  { id: 'n208', value: null, style: 'endArrow=none;html=1;rounded=0;', vertex: null, edge: '1', source: 'n203', target: 'n201', parent: '1', gx: null, gy: null, gw: null, gh: null, grel: '1' },
  { id: 'n209', value: null, style: 'endArrow=none;html=1;rounded=0;', vertex: null, edge: '1', source: 'n3', target: 'n204', parent: '1', gx: null, gy: null, gw: null, gh: null, grel: '1' },
  { id: 'n210', value: null, style: 'endArrow=none;html=1;rounded=0;', vertex: null, edge: '1', source: 'n204', target: 'n201', parent: '1', gx: null, gy: null, gw: null, gh: null, grel: '1', points: [[860, 170], [860, 220], [480, 220], [480, 160]] },
  { id: 'n211', value: '1', style: 'edgeLabel;html=1;align=center;verticalAlign=middle;resizable=0;points=[];inheritText=1;defaultLabelBackgroundColor=page;labelPadding=0 4;', vertex: '1', edge: null, source: null, target: null, parent: 'n205', gx: '-0.5', gy: null, gw: null, gh: null, grel: '1' },
  { id: 'n212', value: 'N', style: 'edgeLabel;html=1;align=center;verticalAlign=middle;resizable=0;points=[];inheritText=1;defaultLabelBackgroundColor=page;labelPadding=0 4;', vertex: '1', edge: null, source: null, target: null, parent: 'n206', gx: '0.5', gy: null, gw: null, gh: null, grel: '1' },
  { id: 'n213', value: '1', style: 'edgeLabel;html=1;align=center;verticalAlign=middle;resizable=0;points=[];inheritText=1;defaultLabelBackgroundColor=page;labelPadding=0 4;', vertex: '1', edge: null, source: null, target: null, parent: 'n207', gx: '-0.5', gy: null, gw: null, gh: null, grel: '1' },
  { id: 'n214', value: 'N', style: 'edgeLabel;html=1;align=center;verticalAlign=middle;resizable=0;points=[];inheritText=1;defaultLabelBackgroundColor=page;labelPadding=0 4;', vertex: '1', edge: null, source: null, target: null, parent: 'n208', gx: '0.5', gy: null, gw: null, gh: null, grel: '1' },
  { id: 'n215', value: '1', style: 'edgeLabel;html=1;align=center;verticalAlign=middle;resizable=0;points=[];inheritText=1;defaultLabelBackgroundColor=page;labelPadding=0 4;', vertex: '1', edge: null, source: null, target: null, parent: 'n209', gx: '-0.5', gy: null, gw: null, gh: null, grel: '1' },
  { id: 'n216', value: 'N', style: 'edgeLabel;html=1;align=center;verticalAlign=middle;resizable=0;points=[];inheritText=1;defaultLabelBackgroundColor=page;labelPadding=0 4;', vertex: '1', edge: null, source: null, target: null, parent: 'n210', gx: '0.5', gy: null, gw: null, gh: null, grel: '1' },
  { id: 'n217', value: '跨页外键：同意主体/邀请发出人的 1 端指向用户账户表（第1页 sys_user）；邀请档案的 1 端指向用户健康档案表（第1页 user_profile）；完整连线见第4页总览。', style: 'text;html=1;align=left;verticalAlign=top;fontSize=11;', vertex: '1', edge: null, source: null, target: null, parent: '1', gx: '40', gy: '260', gw: '900', gh: '40', grel: null },
];
oldPages.push({ cells: govPageCells });

// ---------- 表 <-> 旧图节点映射（与 DEC-046 表名对照一致） ----------
const pageTables = [
  { n2: 'sys_user', n3: 'user_profile', n4: 'profile_allergy', n5: 'allergen', n6: 'profile_access', n7: 'screening_record', n8: 'adverse_reaction', n9: 'medication_record', n10: 'ai_advice_record', n11: 'screening_detail', n12: 'drug', n13: 'drug_ingredient' },
  { n2: 'drug_alias', n3: 'ingredient_alias', n4: 'allergen_alias', n5: 'drug', n6: 'drug_ingredient', n7: 'ingredient', n8: 'ingredient_allergen', n9: 'allergen', n10: 'drug_instruction', n11: 'ingredient_source', n12: 'ingredient_category', n13: 'drug_category', n14: 'allergen_reaction', n15: 'drug_source', n16: 'knowledge_source', n17: 'knowledge_reaction' },
  { n2: 'sys_user', n3: 'ai_conversation', n4: 'ai_conversation_message', n5: 'agent_pending_write', n6: 'ai_web_search_usage', n7: 'ai_tool_call_log', n8: 'drug', n9: 'ai_rag_document', n10: 'ai_rag_chunk', n11: 'knowledge_import_batch', n12: 'knowledge_import_error', n13: 'knowledge_schema_version', n14: 'knowledge_source', n15: 'rag_schema_version', n16: 'knowledge_audit_log', n65: 'ai_llm_usage' },
  { n200: 'user_consent', n201: 'family_invitation' },
];
const dropCells = [
  new Set(['n1', 'n84', 'n85', 'n86']),
  new Set(['n1', 'n98', 'n99', 'n100']),
  new Set(['n1', 'n62', 'n63', 'n64']),
  new Set(),
];
const tableName = {}; // table -> 中文实体名
for (let p = 0; p < 4; p++) {
  for (const c of oldPages[p].cells) {
    const t = pageTables[p][c.id];
    if (t && !tableName[t]) tableName[t] = c.value;
  }
}

// ---------- 字段与属性短名 ----------
const columns = {}; // table -> [{name,label,pk}]
const emptyFallback = { created_at: '创建时间', updated_at: '更新时间', started_at: '开始时间', finished_at: '结束时间', applied_at: '应用时间' };
const overrides = {
  'adverse_reaction.severity_code': '严重程度', 'adverse_reaction.report_source': '报告来源', 'adverse_reaction.outcome_desc': '后续情况',
  'agent_pending_write.tool_name': '工具名', 'agent_pending_write.status': '草稿状态',
  'ai_advice_record.request_status': '请求状态', 'ai_advice_record.advice_id': '建议主键', 'ai_advice_record.input_summary': '输入摘要', 'ai_advice_record.response_text': '辅助说明文本', 'ai_advice_record.prompt_tokens': '输入token数', 'ai_advice_record.completion_tokens': '输出token数',
  'ai_conversation.record_status': '记录状态', 'ai_conversation.message_count': '消息条数',
  'ai_conversation_message.role': '消息角色', 'ai_conversation_message.evidence_status': '证据状态', 'ai_conversation_message.record_status': '记录状态', 'ai_conversation_message.fallback': '降级标记', 'ai_conversation_message.tool_calls_json': '工具调用快照',
  'ai_rag_chunk.record_status': '记录状态', 'ai_rag_chunk.content_hash': '内容哈希', 'ai_rag_chunk.chunk_no': '分段序号', 'ai_rag_chunk.embedding_json': '向量数组',
  'ai_rag_document.doc_type': '文档类型', 'ai_rag_document.review_status': '审核状态', 'ai_rag_document.record_status': '记录状态', 'ai_rag_document.file_hash': '文件哈希',
  'ai_tool_call_log.call_status': '调用状态', 'ai_tool_call_log.error_message': '失败原因', 'ai_tool_call_log.tool_params_json': '参数快照',
  'ai_web_search_usage.used_count': '已用次数',
  'allergen.category_code': '类别编码', 'allergen.record_status': '记录状态',
  'allergen_reaction.relation_type': '关联类型', 'allergen_reaction.review_status': '审核状态',
  'drug.drug_status': '药品状态', 'drug.indications': '适应症', 'drug.approval_no': '批准文号', 'drug.label_version': '说明书版本',
  'drug_alias.alias_type': '别名类型',
  'drug_category.category_type': '类别类型', 'drug_category.record_status': '记录状态',
  'drug_ingredient.ingredient_role': '成分角色',
  'drug_instruction.section_code': '段落编码', 'drug_instruction.review_status': '审核状态', 'drug_instruction.record_status': '记录状态',
  'drug_source.is_primary': '是否主要来源', 'drug_source.verified_status': '核验状态', 'drug_source.source_item_ref': '来源条目定位',
  'ingredient.ingredient_type': '成分类型', 'ingredient.record_status': '记录状态',
  'ingredient_allergen.match_type': '匹配类型', 'ingredient_allergen.risk_level': '提示级别', 'ingredient_allergen.review_status': '审核状态',
  'ingredient_category.is_primary': '是否主类别', 'ingredient_category.review_status': '审核状态',
  'ingredient_source.is_primary': '是否主要来源', 'ingredient_source.verified_status': '核验状态', 'ingredient_source.source_id': '知识来源',
  'knowledge_audit_log.entity_type': '对象类型', 'knowledge_audit_log.operation_type': '操作类型', 'knowledge_audit_log.change_reason': '变更原因',
  'knowledge_import_batch.import_type': '导入类型', 'knowledge_import_batch.status': '批次状态', 'knowledge_import_batch.file_hash': '文件哈希',
  'knowledge_import_error.severity': '错误级别',
  'knowledge_reaction.reaction_type': '反应类型', 'knowledge_reaction.severity_code': '严重程度', 'knowledge_reaction.record_status': '记录状态',
  'knowledge_source.source_type': '来源类型', 'knowledge_source.source_status': '来源状态', 'knowledge_source.source_url': '来源地址', 'knowledge_source.document_no': '文件编号', 'knowledge_source.license_note': '授权说明',
  'medication_record.medication_status': '用药状态',
  'profile_access.permission_code': '权限级别', 'profile_access.access_status': '授权状态',
  'profile_allergy.severity_code': '严重程度', 'profile_allergy.record_status': '确认状态', 'profile_allergy.source_type': '记录来源', 'profile_allergy.reaction_desc': '过敏反应描述',
  'screening_detail.ingredient_role_snapshot': '成分角色快照', 'screening_detail.match_status': '匹配状态', 'screening_detail.allergy_record_snapshot': '过敏记录快照', 'screening_detail.profile_allergy_id': '个人过敏记录', 'screening_detail.reason': '匹配说明',
  'screening_record.match_status': '匹配状态', 'screening_record.risk_level': '风险级别', 'screening_record.input_drug_name': '原始输入药名', 'screening_record.drug_name_snapshot': '药品名称快照',
  'sys_user.role_code': '角色', 'sys_user.account_status': '账户状态',
  'user_profile.relation_to_owner': '与户主关系', 'user_profile.is_default': '是否默认', 'user_profile.profile_status': '档案状态',
};
function shortLabel(table, col, comment) {
  const key = `${table}.${col}`;
  if (overrides[key]) return overrides[key];
  let s = (comment || '').trim();
  if (!s) s = emptyFallback[col] || '';
  s = s.split(/[（(，,；;。：:]/)[0].trim();
  return s;
}
for (const line of readText('backend/.run/er-columns.txt').split(/\r?\n/)) {
  if (!line.trim()) continue;
  const [t, c, cm, k] = line.split('\t');
  (columns[t] ||= []).push({ name: c, label: shortLabel(t, c, cm), pk: k === 'PRI' });
}
// V010 字段导出缺失时按 DDL 兜底（deploy/migrations/V010__ai_llm_usage.sql）
if (!columns['ai_llm_usage']) {
  columns['ai_llm_usage'] = [
    { name: 'usage_id', label: '用量主键', pk: true },
    { name: 'conversation_id', label: '关联会话', pk: false },
    { name: 'user_id', label: '调用用户', pk: false },
    { name: 'purpose', label: '调用用途', pk: false },
    { name: 'provider', label: '提供方', pk: false },
    { name: 'model', label: '模型名称', pk: false },
    { name: 'prompt_tokens', label: '输入token数', pk: false },
    { name: 'completion_tokens', label: '输出token数', pk: false },
    { name: 'total_tokens', label: '总token数', pk: false },
    { name: 'first_token_ms', label: '首字延迟', pk: false },
    { name: 'elapsed_ms', label: '调用耗时', pk: false },
    { name: 'created_at', label: '记录时间', pk: false },
  ];
}
// V011 字段导出缺失时按 DDL 兜底（deploy/migrations/V011__consent_and_opaque_invitation.sql）
if (!columns['user_consent']) {
  columns['user_consent'] = [
    { name: 'consent_id', label: '同意主键', pk: true },
    { name: 'user_id', label: '同意用户', pk: false },
    { name: 'consent_version', label: '同意版本', pk: false },
    { name: 'purpose_code', label: '处理目的', pk: false },
    { name: 'agreed_at', label: '同意时间', pk: false },
    { name: 'withdrawn_at', label: '撤回时间', pk: false },
    { name: 'created_at', label: '创建时间', pk: false },
  ];
}
if (!columns['family_invitation']) {
  columns['family_invitation'] = [
    { name: 'invitation_id', label: '邀请主键', pk: true },
    { name: 'owner_user_id', label: '发出所有者', pk: false },
    { name: 'profile_id', label: '共享档案', pk: false },
    { name: 'permission_code', label: '权限级别', pk: false },
    { name: 'token_hash', label: '令牌哈希', pk: false },
    { name: 'expires_at', label: '过期时间', pk: false },
    { name: 'accepted_at', label: '接受时间', pk: false },
    { name: 'accepted_by_user_id', label: '接受者', pk: false },
    { name: 'revoked_at', label: '撤销时间', pk: false },
    { name: 'created_at', label: '创建时间', pk: false },
  ];
}
const bad = [];
for (const [t, cols] of Object.entries(columns)) {
  for (const c of cols) {
    if (!c.label || c.label.includes('/') || [...c.label].length > 8) bad.push(`${t}.${c.name} -> "${c.label}"`);
  }
}
if (bad.length) { console.error('需要补充短名映射:\n' + bad.join('\n')); process.exit(1); }

// ---------- XML 输出 ----------
const esc = (s) => String(s ?? '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
function cellXml(c, { idPrefix = '', dx = 0, dy = 0, idMap = null, floatEdges = false, points = null } = {}) {
  const id = idPrefix + c.id;
  const attrs = [`id="${esc(id)}"`];
  if (c.value != null && c.value !== '') attrs.push(`value="${esc(c.value)}"`);
  let style = c.style || '';
  if (floatEdges && c.edge === '1') style = style.replace(/(exit|entry)[XYD][xy]?=[^;]*;/g, '');
  if (style) attrs.push(`style="${esc(style)}"`);
  if (c.vertex === '1') attrs.push('vertex="1"');
  if (c.edge === '1') attrs.push('edge="1"');
  const parent = c.parent === '0' ? '0' : c.parent === '1' ? '1' : idPrefix + c.parent;
  attrs.push(`parent="${esc(parent)}"`);
  if (c.source) attrs.push(`source="${esc(idMap?.[c.source] ?? (idPrefix + c.source))}"`);
  if (c.target) attrs.push(`target="${esc(idMap?.[c.target] ?? (idPrefix + c.target))}"`);
  let geo = '';
  if (c.grel === '1') {
    const gx = c.gx != null ? ` x="${c.gx}"` : '';
    const pts = points || c.points;
    const ptsXml = pts ? `<Array as="points">${pts.map(([px, py]) => `<mxPoint x="${Math.round(px)}" y="${Math.round(py)}"/>`).join('')}</Array>` : '';
    geo = `<mxGeometry${gx} relative="1" as="geometry">${ptsXml}</mxGeometry>`;
  } else if (c.gx != null) {
    geo = `<mxGeometry x="${+c.gx + dx}" y="${+c.gy + dy}" width="${c.gw}" height="${c.gh}" as="geometry"/>`;
  }
  return geo ? `<mxCell ${attrs.join(' ')}>${geo}</mxCell>` : `<mxCell ${attrs.join(' ')}/>`;
}
const ROOT = '<mxCell id="0"/><mxCell id="1" parent="0"/>';
function diagramXml(name, cells) {
  return `<diagram id="${esc(name)}" name="${esc(name)}"><mxGraphModel dx="1400" dy="900" grid="0" gridSize="10" guides="1" tooltips="1" connect="1" arrows="1" fold="1" page="0" pageScale="1" pageWidth="1654" pageHeight="2336" math="0" shadow="0"><root>${ROOT}${cells.join('')}</root></mxGraphModel></diagram>`;
}

// ---------- 第 1-3 页：去文字 ----------
const cleanPages = oldPages.slice(0, 3).map((p, i) => {
  const cells = p.cells.filter((c) => c.id !== '0' && c.id !== '1' && !dropCells[i].has(c.id));
  return diagramXml(['第1页-核心业务', '第2页-知识图谱', '第3页-AI助手与RAG'][i], cells.map((c) => cellXml(c)));
});
// 第 8 页（同意与邀请）物理位置放在总览之后，保持既有 1-7 页导出索引不变
const govPage = diagramXml('第8页-同意与邀请',
  oldPages[3].cells.filter((c) => c.id !== '0' && c.id !== '1').map((c) => cellXml(c)));

// ---------- 第 4 页：全库总览（三块拼接，共享实体合并） ----------
function bbox(cells) {
  const v = cells.filter((c) => c.vertex === '1' && c.gx != null && c.parent === '1');
  return { minX: Math.min(...v.map((c) => +c.gx)), minY: Math.min(...v.map((c) => +c.gy)), maxX: Math.max(...v.map((c) => +c.gx + +c.gw)), maxY: Math.max(...v.map((c) => +c.gy + +c.gh)) };
}
const kept = oldPages.map((p, i) => p.cells.filter((c) => c.id !== '0' && c.id !== '1' && !dropCells[i].has(c.id)));
// 去掉第2页与第1页重复的「组成」联系（drug 1—组成—N drug_ingredient）
kept[1] = kept[1].filter((c) => !['n21', 'n34', 'n36'].includes(c.id) && c.parent !== 'n34' && c.parent !== 'n36');
const b = kept.map(bbox);
const offsets = [
  { dx: 0, dy: 0 },
  { dx: b[0].maxX + 260 - b[1].minX, dy: b[0].minY - b[1].minY },
  { dx: 620 - b[2].minX, dy: Math.max(b[0].maxY, b[1].maxY) + 280 - b[2].minY },
];
offsets.push({ dx: Math.max(b[0].maxX + offsets[0].dx, b[1].maxX + offsets[1].dx, b[2].maxX + offsets[2].dx) + 260 - b[3].minX, dy: b[0].minY - b[3].minY });
const prefixes = ['c_', 'k_', 'a_', 'g_'];
const canonical = {}; // table -> 总览节点 id
const idMap = {};     // 每页旧 id -> 总览 id（共享实体指向首个实体）
for (let p = 0; p < 4; p++) {
  for (const [nid, t] of Object.entries(pageTables[p])) {
    const full = prefixes[p] + nid;
    if (!canonical[t]) canonical[t] = full;
    idMap[p + ':' + nid] = canonical[t];
  }
}
// 第 8 页跨块外键端点指向第 1 页共享实体
idMap['3:n2'] = canonical['sys_user'];
idMap['3:n3'] = canonical['user_profile'];
// ---------- 第 4 页跨块长线避障：检测直线穿框，改走空白走廊折线 ----------
const oVerts = [];
const oEdges = [];
for (let p = 0; p < 4; p++) {
  for (const c of kept[p]) {
    const full = prefixes[p] + c.id;
    const mapped = idMap[p + ':' + c.id] ?? full;
    const t = pageTables[p][c.id];
    if (c.vertex === '1' && c.gx != null && c.parent === '1' && !/^text;/.test(c.style || '')) {
      if (t && canonical[t] !== full) continue;
      oVerts.push({ id: mapped, x: +c.gx + offsets[p].dx, y: +c.gy + offsets[p].dy, w: +c.gw, h: +c.gh, diamond: /rhombus/.test(c.style || '') });
    }
    if (c.edge === '1' && c.source && c.target) {
      const rs = idMap[p + ':' + c.source] ?? prefixes[p] + c.source;
      const rt = idMap[p + ':' + c.target] ?? prefixes[p] + c.target;
      oEdges.push({ key: rs + '>' + rt, rs, rt, hasPoints: Array.isArray(c.points) });
    }
  }
}
const vById = Object.fromEntries(oVerts.map((v) => [v.id, v]));
const center = (v) => [v.x + v.w / 2, v.y + v.h / 2];
const polyOf = (v) => (v.diamond
  ? [[v.x + v.w / 2, v.y], [v.x + v.w, v.y + v.h / 2], [v.x + v.w / 2, v.y + v.h], [v.x, v.y + v.h / 2]]
  : [[v.x, v.y], [v.x + v.w, v.y], [v.x + v.w, v.y + v.h], [v.x, v.y + v.h]]);
const orient = (a, b, c) => Math.sign((b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]));
const segSeg = (a, b, c, d) => orient(a, b, c) !== orient(a, b, d) && orient(c, d, a) !== orient(c, d, b);
const inPoly = (p, poly) => {
  let inside = false;
  for (let i = 0, j = poly.length - 1; i < poly.length; j = i++) {
    if ((poly[i][1] > p[1]) !== (poly[j][1] > p[1]) && p[0] < ((poly[j][0] - poly[i][0]) * (p[1] - poly[i][1])) / (poly[j][1] - poly[i][1]) + poly[i][0]) inside = !inside;
  }
  return inside;
};
const segHits = (a, b, poly) => inPoly(a, poly) || inPoly(b, poly) || poly.some((pt, i) => segSeg(a, b, pt, poly[(i + 1) % poly.length]));
const routeHits = (pts, skip) => {
  for (let i = 0; i < pts.length - 1; i++) {
    for (const v of oVerts) {
      if (skip.includes(v.id)) continue;
      if (segHits(pts[i], pts[i + 1], polyOf(v))) return v.id;
    }
  }
  return null;
};
const xGapMids = (verts) => {
  const iv = verts.map((v) => [v.x, v.x + v.w]).sort((a, b) => a[0] - b[0]);
  const merged = [];
  for (const [a, b2] of iv) {
    const last = merged[merged.length - 1];
    if (last && a <= last[1]) last[1] = Math.max(last[1], b2);
    else merged.push([a, b2]);
  }
  const gaps = [];
  for (let i = 0; i < merged.length - 1; i++) {
    if (merged[i + 1][0] - merged[i][1] >= 50) gaps.push((merged[i][1] + merged[i + 1][0]) / 2);
  }
  return gaps;
};
const coreRight = b[0].maxX + offsets[0].dx;
const topBottom = Math.max(b[0].maxY + offsets[0].dy, b[1].maxY + offsets[1].dy,
  b[2].maxY + offsets[2].dy, b[3].maxY + offsets[3].dy);
const gyCands = [topBottom + 70, topBottom + 140, topBottom + 210];
const gxSide = [coreRight + 130];
const coreGaps = xGapMids(oVerts.filter((v) => v.id.startsWith('c_')));
const knowGaps = xGapMids(oVerts.filter((v) => v.id.startsWith('k_')));
const govGaps = xGapMids(oVerts.filter((v) => v.id.startsWith('g_')));
const gyTop = Math.min(...oVerts.map((v) => v.y)) - 90;
const routes = {};
const unrouted = [];
for (const e of oEdges) {
  const s = vById[e.rs];
  const t = vById[e.rt];
  if (!s || !t) continue;
  if (e.hasPoints) continue; // 已带手工走廊折线的边不再自动路由
  const cs = center(s);
  const ct = center(t);
  if (!routeHits([cs, ct], [e.rs, e.rt])) continue;
  const cands = [];
  for (const gy of gyCands) {
    cands.push([[s.x + s.w / 2, gy], [t.x + t.w / 2, gy]]);
    for (const gx of coreGaps) cands.push([[gx, s.y + s.h + 50], [gx, gy], [t.x + t.w / 2, gy]]);
    for (const gx of gxSide) cands.push([[s.x + s.w / 2, gy], [gx, gy], [gx, t.y + t.h / 2]]);
    // 目标正上方有其他节点时：走廊下行后从目标左/右侧水平接入
    for (const gx of coreGaps) {
      cands.push([[gx, s.y + s.h + 50], [gx, gy], [t.x - 60, gy], [t.x - 60, t.y + t.h / 2]]);
      cands.push([[gx, s.y + s.h + 50], [gx, gy], [t.x + t.w + 60, gy], [t.x + t.w + 60, t.y + t.h / 2]]);
    }
  }
  for (const gx of [...coreGaps, ...gxSide, ...knowGaps, ...govGaps]) cands.push([[gx, s.y + s.h / 2], [gx, t.y + t.h / 2]]);
  for (const gx of [...knowGaps, ...gxSide, ...govGaps]) cands.push([[s.x + s.w / 2, gyTop], [gx, gyTop], [gx, t.y + t.h / 2]]);
  const pick = cands.find((pts) => !routeHits([cs, ...pts, ct], [e.rs, e.rt]));
  if (pick) routes[e.key] = pick;
  else unrouted.push(e.key);
  if (!pick && process.env.ER_DEBUG) {
    console.warn('DEBUG ' + e.key + ' s=' + JSON.stringify(s) + ' t=' + JSON.stringify(t));
    cands.slice(0, 14).forEach((pts, i) => {
      const h = routeHits([cs, ...pts, ct], [e.rs, e.rt]);
      console.warn(`  cand${i} hit=${h} ${h ? JSON.stringify(vById[h]) : ''} pts=${JSON.stringify(pts)}`);
    });
  }
}
if (unrouted.length) console.warn('仍穿框的连线: ' + unrouted.join(', '));
console.log(`避障路由: ${Object.keys(routes).length} 条跨块长线改走走廊`);
const overviewCells = [];
for (let p = 0; p < 4; p++) {
  const localMap = {};
  for (const c of kept[p]) localMap[c.id] = idMap[p + ':' + c.id] ?? prefixes[p] + c.id;
  if (p === 3) {
    // 跨块外键端点（sys_user/user_profile 在第 1 页）重映射到共享实体
    localMap['n2'] = idMap['3:n2'];
    localMap['n3'] = idMap['3:n3'];
  }
  for (const c of kept[p]) {
    const t = pageTables[p][c.id];
    if (t && canonical[t] !== prefixes[p] + c.id) continue; // 共享实体只保留首个
    // 跨块连线（端点被合并到别的块）改为浮动连接，避免固定出入点方向错误
    let float = false;
    let points = null;
    if (c.edge === '1') {
      const sBlock = (idMap[p + ':' + c.source] || '').split('_')[0];
      const tBlock = (idMap[p + ':' + c.target] || '').split('_')[0];
      float = (sBlock && sBlock !== prefixes[p][0]) || (tBlock && tBlock !== prefixes[p][0]);
      const rs = idMap[p + ':' + c.source] ?? prefixes[p] + c.source;
      const rt = idMap[p + ':' + c.target] ?? prefixes[p] + c.target;
      points = routes[rs + '>' + rt] ?? null;
    }
    const xml = cellXml(c, { idPrefix: prefixes[p], dx: offsets[p].dx, dy: offsets[p].dy, floatEdges: float, points });
    // 端点/父节点重映射
    overviewCells.push(xml.replace(/(source|target|parent)="([^"]+)"/g, (m, a, v) => {
      if (v === '0' || v === '1') return m;
      const remap = localMap[v.slice(prefixes[p].length)];
      return remap ? `${a}="${remap}"` : m;
    }));
  }
}
const overviewPage = diagramXml('第4页-全库总览', overviewCells);

// ---------- 第 5-7 页：实体-属性 ----------
const attrGroups = [
  ['第5页-核心业务属性', ['sys_user', 'user_profile', 'profile_allergy', 'allergen', 'profile_access', 'screening_record', 'adverse_reaction', 'medication_record', 'ai_advice_record', 'screening_detail', 'drug', 'drug_ingredient']],
  ['第6页-知识图谱属性', ['drug_alias', 'ingredient_alias', 'allergen_alias', 'ingredient', 'ingredient_allergen', 'drug_instruction', 'ingredient_source', 'ingredient_category', 'drug_category', 'allergen_reaction', 'drug_source', 'knowledge_source', 'knowledge_reaction']],
  ['第7页-AI助手与RAG属性', ['ai_conversation', 'ai_conversation_message', 'agent_pending_write', 'ai_web_search_usage', 'ai_tool_call_log', 'ai_llm_usage', 'ai_rag_document', 'ai_rag_chunk', 'knowledge_import_batch', 'knowledge_import_error', 'knowledge_schema_version', 'rag_schema_version', 'knowledge_audit_log']],
  ['第8页-同意与邀请属性', ['user_consent', 'family_invitation']],
];
let seed = 20261207;
const jitter = (n) => { seed = (seed * 1103515245 + 12345) % 2147483648; return ((seed / 2147483648) - 0.5) * 2 * n; };
const labelW = (s) => [...s].reduce((w, ch) => w + (/[\u4e00-\u9fff]/.test(ch) ? 12 : 7), 0);
function attrPage(name, tables) {
  const cells = [];
  const cellW = 820, gapX = 40, gapY = 70, cols = 3;
  let x = 40, y = 40, rowH = 0, col = 0;
  for (const t of tables) {
    const attrs = columns[t];
    if (!attrs) throw new Error('缺少字段: ' + t);
    const half = Math.ceil(attrs.length / 2);
    const sideMax = Math.max(half, attrs.length - half);
    const clusterH = Math.max(300, sideMax * 48 + 110);
    if (col === cols) { col = 0; x = 40; y += rowH + gapY; rowH = 0; }
    const cx = x + cellW / 2 + jitter(4), cy = y + clusterH / 2 + jitter(4);
    const eid = `${t}_e`;
    cells.push(`<mxCell id="${eid}" value="${esc(tableName[t])}" style="rounded=0;whiteSpace=wrap;html=1;" vertex="1" parent="1"><mxGeometry x="${cx - 75}" y="${cy - 30}" width="150" height="60" as="geometry"/></mxCell>`);
    attrs.forEach((a, i) => {
      const left = i < half;
      const idx = left ? i : i - half;
      const count = left ? half : attrs.length - half;
      const ax = cx + (left ? -290 : 290) + jitter(6);
      const ay = cy + (idx - (count - 1) / 2) * 48 + jitter(4);
      const w = Math.max(72, labelW(a.label) + 26), h = 34;
      const aid = `${t}_a${i}`;
      const label = esc(a.pk ? `<u>${a.label}</u>` : a.label);
      cells.push(`<mxCell id="${aid}" value="${label}" style="ellipse;whiteSpace=wrap;html=1;fontSize=11;" vertex="1" parent="1"><mxGeometry x="${Math.round(ax - w / 2)}" y="${Math.round(ay - h / 2)}" width="${Math.round(w)}" height="${h}" as="geometry"/></mxCell>`);
      cells.push(`<mxCell id="${t}_l${i}" style="endArrow=none;html=1;rounded=0;" edge="1" parent="1" source="${eid}" target="${aid}"><mxGeometry relative="1" as="geometry"/></mxCell>`);
    });
    rowH = Math.max(rowH, clusterH);
    x += cellW + gapX; col++;
  }
  return diagramXml(name, cells);
}
const attrPages = attrGroups.map(([n, ts]) => attrPage(n, ts));

const xml = `<mxfile host="app.diagrams.net" type="device">${cleanPages.join('')}${overviewPage}${govPage}${attrPages.join('')}</mxfile>`;
fs.writeFileSync(path.join(root, 'docs/design/ER_DIAGRAM.drawio'), xml, 'utf8');
const totalAttrs = Object.values(columns).reduce((s, c) => s + c.length, 0);
console.log(`OK: 9 页（逻辑 1-8，总览为第 4）；实体 ${Object.keys(columns).length}；属性 ${totalAttrs}；总览节点 ${overviewCells.length}`);
