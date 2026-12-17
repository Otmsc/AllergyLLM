// 生成 UML 类图（docs/design/CLASS_DIAGRAM.drawio，3 页，DEC-073）。
// 页1 Agent 调度与工具子系统；页2 混合 RAG 检索子系统；页3 LLM 服务与会话子系统。
// 所有类、字段、方法签名均策展自 backend/src/main/java/com/hnucm/allergy 真实源码
// （用 backend/.run/extract_class_signatures.mjs 提取并逐一核对；节选节点以省略行标注）。
// 用法：node scripts/generate_class_drawio.mjs
// 导出：& "D:\draw\draw.io\draw.io.exe" -x -f png -s 2 -p <1|2|3> --no-sandbox -o <out.png> docs/design/CLASS_DIAGRAM.drawio
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const esc = (s) => String(s ?? '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
const labelW = (s) => [...s].reduce((w, ch) => w + (/[\u0000-\u00ff]/.test(ch) ? 6.6 : 12), 0);

// ---------- 行渲染：§ 前缀=static 下划线；… 开头=灰色省略行 ----------
const LINE_H = 16, HR_H = 12, NAME_H = 20, STEREO_H = 15, PAD = 12;
function wrapLine(text, maxW) {
  if (labelW(text) <= maxW) return [text];
  // 优先在泛型深度为 0 的逗号处折行
  const cuts = [];
  let depth = 0;
  for (let i = 0; i < text.length; i++) {
    const ch = text[i];
    if (ch === '<') depth++;
    else if (ch === '>') depth--;
    else if (ch === ',' && depth === 0 && text[i + 1] === ' ') cuts.push(i + 2);
  }
  const segs = [];
  let prev = 0;
  for (const c of cuts) { segs.push(text.slice(prev, c)); prev = c; }
  segs.push(text.slice(prev));
  const lines = [];
  let cur = '';
  for (const seg of segs) {
    const candidate = cur ? cur + seg : seg;
    if (cur && labelW(candidate) > maxW) { lines.push(cur); cur = '    ' + seg; }
    else cur = candidate;
  }
  if (cur) lines.push(cur);
  return lines;
}
function renderLine(raw) {
  const isStatic = raw.startsWith('§');
  const isEllipsis = raw.startsWith('…');
  const text = isStatic ? raw.slice(1) : raw;
  let html = esc(text);
  if (isStatic) html = `<u>${html}</u>`;
  if (isEllipsis) html = `<font color="#888888"><i>${html}</i></font>`;
  return html;
}

// ---------- 节点 ----------
function makeNode(n) {
  const maxW = n.maxW ?? 470;
  const wrapAll = (arr) => arr.flatMap((l) => wrapLine(l.startsWith('§') ? l.slice(1) : l, maxW - 26).map((seg, i) => (l.startsWith('§') ? '§' : '') + seg));
  const fields = wrapAll(n.fields ?? []);
  const methods = wrapAll(n.methods ?? []);
  const hasMethodBox = !n.noMethods;
  const nameW = labelW(n.name) + 10;
  const stereoW = n.stereo ? labelW(n.stereo) : 0;
  const bodyW = Math.max(0, ...fields.map((l) => labelW(l.replace(/^§/, ''))), ...methods.map((l) => labelW(l.replace(/^§/, ''))));
  const w = Math.max(n.minW ?? 200, bodyW + 26, nameW + 26, stereoW + 26);
  const h = PAD + (n.stereo ? STEREO_H : 0) + NAME_H + HR_H
    + (fields.length ? fields.length * LINE_H : 6)
    + (hasMethodBox ? HR_H + (methods.length ? methods.length * LINE_H : 6) : 0) + PAD;
  const header = `<div style="text-align:center;">${n.stereo ? `<font style="font-size:10px">${esc(n.stereo)}</font><br/>` : ''}<b><font style="font-size:12px">${esc(n.name)}</font></b></div>`;
  const box = (lines) => `<div style="text-align:left;font-size:11px;">${lines.length ? lines.map(renderLine).join('<br/>') : '&nbsp;'}</div>`;
  const value = header + '<hr size="1"/>' + box(fields) + (hasMethodBox ? '<hr size="1"/>' + box(methods) : '');
  return { ...n, w, h, value, fields, methods };
}
const nodeStyle = 'rounded=0;whiteSpace=wrap;html=1;verticalAlign=top;align=left;spacingLeft=8;spacingRight=8;spacingTop=4;spacingBottom=4;fillColor=#FFFFFF;strokeColor=#333333;fontSize=11;fontFamily=Helvetica;';

// ---------- 边 ----------
const edgeStyles = {
  impl: 'endArrow=block;endFill=0;dashed=1;',
  dep: 'endArrow=open;dashed=1;',
  assoc: 'endArrow=open;',
  comp: 'startArrow=diamondThin;startFill=1;endArrow=none;',
  nested: 'startArrow=circlePlus;startFill=0;endArrow=none;',
};
function edgeXml(e, i) {
  let style = 'edgeStyle=orthogonalEdgeStyle;rounded=0;html=1;fontSize=10;strokeColor=#444444;' + edgeStyles[e.type];
  if (e.exit) style += `exitX=${e.exit[0]};exitY=${e.exit[1]};exitDx=0;exitDy=0;`;
  if (e.entry) style += `entryX=${e.entry[0]};entryY=${e.entry[1]};entryDx=0;entryDy=0;`;
  const pts = (e.points ?? []).map(([x, y]) => `<mxPoint x="${x}" y="${y}"/>`).join('');
  const geo = `<mxGeometry relative="1" as="geometry">${pts ? `<Array as="points">${pts}</Array>` : ''}${e.lx != null ? `<mxPoint x="${e.lx}" y="${e.ly ?? 0}" as="offset"/>` : ''}</mxGeometry>`;
  const attrs = [`id="e${i}"`, `style="${esc(style)}"`, 'edge="1"', 'parent="1"', `source="${e.from}"`, `target="${e.to}"`];
  if (e.label) attrs.push(`value="${esc(e.label)}"`);
  return `<mxCell ${attrs.join(' ')}>${geo}</mxCell>`;
}

// ---------- 页面组装 ----------
function pageXml(name, title, legend, nodes, edges, notes) {
  const built = nodes.map(makeNode);
  const byId = Object.fromEntries(built.map((n) => [n.id, n]));
  // 碰撞检测（仅报告，不中断）
  for (let i = 0; i < built.length; i++) {
    for (let j = i + 1; j < built.length; j++) {
      const a = built[i], b = built[j];
      if (a.x < b.x + b.w && b.x < a.x + a.w && a.y < b.y + b.h && b.y < a.y + a.h) {
        console.error(`[碰撞] ${name}: ${a.id}(${a.x},${a.y},${a.w},${a.h}) x ${b.id}(${b.x},${b.y},${b.w},${b.h})`);
      }
    }
  }
  for (const e of edges) {
    if (!byId[e.from] || !byId[e.to]) console.error(`[缺节点] ${name}: ${e.from} -> ${e.to}`);
  }
  const cells = [];
  cells.push(`<mxCell id="title" value="${esc(title)}" style="text;html=1;fontSize=18;fontStyle=1;align=left;verticalAlign=middle;" vertex="1" parent="1"><mxGeometry x="40" y="10" width="1600" height="30" as="geometry"/></mxCell>`);
  cells.push(`<mxCell id="legend" value="${esc(legend)}" style="text;html=1;fontSize=11;fontColor=#666666;align=left;verticalAlign=middle;" vertex="1" parent="1"><mxGeometry x="40" y="44" width="2200" height="24" as="geometry"/></mxCell>`);
  for (const n of built) {
    cells.push(`<mxCell id="${n.id}" value="${esc(n.value)}" style="${nodeStyle}" vertex="1" parent="1"><mxGeometry x="${n.x}" y="${n.y}" width="${Math.round(n.w)}" height="${Math.round(n.h)}" as="geometry"/></mxCell>`);
  }
  edges.forEach((e, i) => cells.push(edgeXml(e, i)));
  (notes ?? []).forEach((nt, i) => {
    cells.push(`<mxCell id="note${i}" value="${esc(nt.text)}" style="shape=note;whiteSpace=wrap;html=1;fontSize=11;align=left;spacing=8;fillColor=#FFF9E6;strokeColor=#B3A26B;" vertex="1" parent="1"><mxGeometry x="${nt.x}" y="${nt.y}" width="${nt.w}" height="${nt.h}" as="geometry"/></mxCell>`);
  });
  const maxX = Math.max(...built.map((n) => n.x + n.w), ...(notes ?? []).map((n) => n.x + n.w)) + 60;
  const maxY = Math.max(...built.map((n) => n.y + n.h), ...(notes ?? []).map((n) => n.y + n.h)) + 60;
  return `<diagram id="${esc(name)}" name="${esc(name)}"><mxGraphModel dx="1400" dy="900" grid="0" gridSize="10" guides="1" tooltips="1" connect="1" arrows="1" fold="1" page="0" pageScale="1" pageWidth="${Math.round(maxX)}" pageHeight="${Math.round(maxY)}" math="0" shadow="0"><root><mxCell id="0"/><mxCell id="1" parent="0"/>${cells.join('')}</root></mxGraphModel></diagram>`;
}

const LEGEND = '记法：+ 公有 / - 私有；下划线 = static；虚线空心三角 = 实现，虚线箭头 = 依赖，实线箭头 = 关联，实心菱形 = 组合，圆圈加号 = 嵌套；省略构造器与 Logger；实体用 Lombok @Data 生成 getter/setter。';
const toolMethods = ['+name(): String', '+description(): String', '+paramSchema(): List<ToolParamSpec>', '+execute(ToolRequest, ToolContext): ToolResult'];

// ================= 页1：Agent 调度与工具子系统 =================
const p1nodes = [
  { id: 'orch', name: 'AgentOrchestrator', x: 700, y: 90, minW: 540, maxW: 580,
    fields: ['-toolRegistry: ToolRegistry', '-auditService: ToolAuditService', '-pendingWriteService: PendingWriteService', '-conversationService: ConversationService', '-promptRegistry: PromptRegistry', '-llmService: LlmService', '-agentProperties: AgentProperties', '-entityRecognizer: EntityRecognizer', '-webSearchService: WebSearchService', '-objectMapper: ObjectMapper'],
    methods: ['+chat(AuthUser, AgentViews.AgentChatRequest): AgentViews.AgentReplyView', '+streamChat(AuthUser, AgentViews.AgentChatRequest): SseEmitter', '-runTools(AuthUser, Long, String, List<ToolCall>, boolean): Prepared', '-callTool(AuthUser, Long, ToolCall): CallOutcome', '-applyRiskAuthority(String, ConversationViews.RiskResultView): String', '-isTopicRelevant(String): boolean', '-fallbackAnswer(Prepared): String', '…（其余私有方法略）'] },
  { id: 'registry', name: 'ToolRegistry', x: 40, y: 90, minW: 360,
    fields: ['-tools: Map<String, AgentTool>'],
    methods: ['+get(String): AgentTool', '+infos(): List<ToolInfo>', '+size(): int', '+call(String, ToolRequest, ToolContext): ToolResult', '-validateParams(AgentTool, ToolRequest): void'] },
  { id: 'req', name: 'ToolRequest', stereo: '«record»', x: 40, y: 290, minW: 300,
    fields: ['args: Map<String, Object>'],
    methods: ['§+of(Map): ToolRequest', '+string(String): String', '+longValue(String): Long'] },
  { id: 'res', name: 'ToolResult', stereo: '«record»', x: 40, y: 470, minW: 340,
    fields: ['toolName: String', 'success: boolean', 'data: Map<String, Object>', 'errorMessage: String'],
    methods: ['§+ok(String, Map): ToolResult', '§+fail(String, String): ToolResult', '§+dataMap(): Map<String, Object>'] },
  { id: 'spec', name: 'ToolParamSpec', stereo: '«record»', x: 40, y: 700, minW: 300, maxW: 340,
    fields: ['name: String', 'type: ParamType', 'required: boolean', 'maxLength: Integer', 'allowedValues: List<String>'],
    methods: ['§+requiredString(String, int): ToolParamSpec', '§+optionalString(String, int): ToolParamSpec', '§+optionalLong(String): ToolParamSpec', '§+optionalEnum(String, int, String...): ToolParamSpec'] },
  { id: 'ptype', name: 'ParamType', stereo: '«enum»', x: 40, y: 960, minW: 160, noMethods: true,
    fields: ['STRING', 'LONG'] },
  { id: 'tool', name: 'AgentTool', stereo: '«interface»', x: 700, y: 500, minW: 440,
    fields: [],
    methods: ['+name(): String', '+description(): String', '+permission(): String {default}', '+paramSchema(): List<ToolParamSpec> {default}', '+execute(ToolRequest, ToolContext): ToolResult'] },
  { id: 'ctx', name: 'ToolContext', stereo: '«record»', x: 1210, y: 500, minW: 240, noMethods: true,
    fields: ['user: AuthUser', 'conversationId: Long'] },
  { id: 'tDrug', name: 'DrugLookupTool', x: 400, y: 720, minW: 330,
    fields: ['§+NAME: String = "DRUG_LOOKUP"', '-support: AgentSupport', '-knowledgeQueryService: KnowledgeQueryService'], methods: toolMethods },
  { id: 'tIng', name: 'IngredientLookupTool', x: 760, y: 720, minW: 330,
    fields: ['§+NAME: String = "INGREDIENT_LOOKUP"', '-support: AgentSupport', '-knowledgeQueryService: KnowledgeQueryService'], methods: toolMethods },
  { id: 'tKnow', name: 'KnowledgeSearchTool', x: 1120, y: 720, minW: 330,
    fields: ['§+NAME: String = "KNOWLEDGE_SEARCH"', '-ragSearchService: RagSearchService'], methods: toolMethods },
  { id: 'tProf', name: 'ProfileAllergyTool', x: 1480, y: 720, minW: 330,
    fields: ['§+NAME: String = "PROFILE_ALLERGY"', '-support: AgentSupport', '-profileService: ProfileService'], methods: toolMethods },
  { id: 'tRisk', name: 'RiskScreeningTool', x: 400, y: 950, minW: 330,
    fields: ['§+NAME: String = "RISK_SCREENING"', '-support: AgentSupport', '-screeningService: ScreeningService', '…（4 个匹配状态常量略）'], methods: toolMethods },
  { id: 'tMed', name: 'MedicationDraftTool', x: 760, y: 950, minW: 330,
    fields: ['§+NAME: String = "MEDICATION_DRAFT"', '-support: AgentSupport', '-pendingWriteService: PendingWriteService'], methods: toolMethods },
  { id: 'tReact', name: 'ReactionDraftTool', x: 1120, y: 950, minW: 330,
    fields: ['§+NAME: String = "REACTION_DRAFT"', '-support: AgentSupport', '-pendingWriteService: PendingWriteService'], methods: toolMethods },
  { id: 'screen', name: 'ScreeningService', stereo: '«boundary · 规则引擎»', x: 1480, y: 1210, minW: 420, maxW: 470,
    fields: ['-profileService: ProfileService', '-drugMapper: DrugMapper', '-drugIngredientMapper: DrugIngredientMapper', '-ingredientAllergenMapper: IngredientAllergenMapper', '…（其余 7 个 Mapper 与常量略）'],
    methods: ['+create(Long, ScreeningRequest): ScreeningView', '+evaluate(Long, Long, Long, String): ScreeningView', '+get(Long, Long): ScreeningView', '+list(Long, Long, int, int): PageView<ScreeningView>'] },
  { id: 'pendingSvc', name: 'PendingWriteService', x: 1880, y: 90, minW: 400, maxW: 440,
    fields: ['§+MEDICATION: String', '§+REACTION: String', '§+PENDING: String', '§+EXECUTED: String', '§+CANCELLED: String', '-pendingMapper: AgentPendingWriteMapper', '-medicationService: MedicationService', '-profileService: ProfileService', '-objectMapper: ObjectMapper'],
    methods: ['+createDraft(Long, Long, String, Object): Long', '+latestPending(Long, Long): AgentPendingWrite', '+executePending(Long, Long): ExecutedWrite', '+requireProfileAccess(Long, Long): void'] },
  { id: 'auditSvc', name: 'ToolAuditService', x: 1880, y: 430, minW: 400, maxW: 470,
    fields: ['§+SUCCESS: String', '§+FAILED: String', '§+DENIED: String', '-auditMapper: AiToolCallLogMapper', '-objectMapper: ObjectMapper'],
    methods: ['+record(Long, Long, String, Map<String, Object>, String, String, long): void', '+listByConversation(Long, int, int): PageView<AuditView>', '+listAll(int, int): PageView<AuditView>', '-mask(Map<String, Object>): Map<String, Object>'] },
  { id: 'pendingEnt', name: 'AgentPendingWrite', stereo: '«entity · agent_pending_write»', x: 1880, y: 720, minW: 300, noMethods: true,
    fields: ['-pendingId: Long', '-conversationId: Long', '-userId: Long', '-toolName: String', '-draftJson: String', '-status: String', '-createdAt: LocalDateTime', '-executedAt: LocalDateTime'] },
  { id: 'logEnt', name: 'AiToolCallLog', stereo: '«entity · ai_tool_call_log»', x: 1880, y: 960, minW: 300, noMethods: true,
    fields: ['-logId: Long', '-conversationId: Long', '-userId: Long', '-toolName: String', '-toolParamsJson: String', '-callStatus: String', '-errorMessage: String', '-durationMs: Integer', '-createdAt: LocalDateTime'] },
];
const p1edges = [
  { from: 'registry', to: 'tool', type: 'assoc', label: '-tools 0..7', exit: [1, 0.5], entry: [0, 0.35], points: [[600, 160], [600, 550]] },
  { from: 'registry', to: 'spec', type: 'dep', label: '«校验»', exit: [0, 0.5], entry: [0, 0.5], points: [[20, 160], [20, 800]] },
  { from: 'tool', to: 'ctx', type: 'nested', exit: [1, 0.3], entry: [0, 0.5] },
  { from: 'spec', to: 'ptype', type: 'nested', exit: [0.5, 1], entry: [0.5, 0] },
  { from: 'tool', to: 'req', type: 'dep', exit: [0, 0.55], entry: [1, 0.5], points: [[650, 570], [650, 350]] },
  { from: 'tool', to: 'res', type: 'dep', exit: [0, 0.8], entry: [1, 0.5], points: [[670, 605], [670, 545]] },
  { from: 'tDrug', to: 'tool', type: 'impl', exit: [0.5, 0], entry: [0.15, 1], points: [[565, 680], [766, 680]] },
  { from: 'tIng', to: 'tool', type: 'impl', exit: [0.5, 0], entry: [0.38, 1], points: [[925, 685], [867, 685]] },
  { from: 'tKnow', to: 'tool', type: 'impl', exit: [0.5, 0], entry: [0.62, 1], points: [[1285, 680], [974, 680]] },
  { from: 'tProf', to: 'tool', type: 'impl', exit: [0.5, 0], entry: [0.85, 1], points: [[1645, 665], [1074, 665]] },
  { from: 'tRisk', to: 'tool', type: 'impl', exit: [0.5, 0], entry: [0.2, 1], points: [[565, 905], [745, 905], [745, 690], [790, 690]] },
  { from: 'tMed', to: 'tool', type: 'impl', exit: [0.5, 0], entry: [0.5, 1], points: [[925, 912], [1105, 912], [1105, 672], [920, 672]] },
  { from: 'tReact', to: 'tool', type: 'impl', exit: [0.5, 0], entry: [0.72, 1], points: [[1285, 918], [1465, 918], [1465, 658], [1017, 658]] },
  { from: 'orch', to: 'registry', type: 'dep', exit: [0, 0.3], entry: [1, 0.3] },
  { from: 'orch', to: 'pendingSvc', type: 'dep', exit: [1, 0.2], entry: [0, 0.3] },
  { from: 'orch', to: 'auditSvc', type: 'dep', exit: [1, 0.6], entry: [0, 0.3], points: [[1800, 290], [1800, 490]] },
  { from: 'tRisk', to: 'screen', type: 'dep', label: '«风险唯一权威»', exit: [0.5, 1], entry: [0.5, 0], points: [[565, 1180], [1690, 1180]] },
  { from: 'tMed', to: 'pendingSvc', type: 'dep', label: '«草稿»', exit: [0.85, 0], entry: [0.25, 1], points: [[1039, 930], [1810, 930], [1810, 380], [1980, 380]] },
  { from: 'tReact', to: 'pendingSvc', type: 'dep', label: '«草稿»', exit: [0.75, 0], entry: [0.75, 1], points: [[1367, 915], [1780, 915], [1780, 360], [2180, 360]] },
  { from: 'pendingSvc', to: 'pendingEnt', type: 'assoc', exit: [1, 0.5], entry: [1, 0.5], points: [[2330, 220], [2330, 810]] },
  { from: 'auditSvc', to: 'logEnt', type: 'assoc', exit: [1, 0.5], entry: [1, 0.5], points: [[2360, 540], [2360, 1060]] },
];
const p1notes = [{ x: 40, y: 1200, w: 640, h: 100, text: '跨页依赖：KnowledgeSearchTool → RagSearchService（页2）；DrugLookupTool / IngredientLookupTool → KnowledgeQueryService、ProfileAllergyTool → ProfileService（知识图谱 / 档案模块）；AgentOrchestrator → LlmService / ConversationService / PromptRegistry（页3）。' }];

// ================= 页2：混合 RAG 检索子系统 =================
const p2nodes = [
  { id: 'search', name: 'RagSearchService', x: 640, y: 90, minW: 560, maxW: 600,
    fields: ['-queryUnderstandingService: QueryUnderstandingService', '-embeddingService: EmbeddingService', '-bm25Retriever: Bm25Retriever', '-vectorRetriever: VectorRetriever', '-fusionService: RrfFusionService', '-graphEnhancer: RagGraphEnhancer', '-conflictDetector: ConflictDetector', '-drugEntityGuard: DrugEntityGuard', '-properties: RagProperties'],
    methods: ['+search(AuthUser, RagSearchRequest): RagViews.RagSearchResponse', '-mergeEvidence(List<RagViews.DocumentHit>, List<RagViews.RelationItem>): List<RagViews.EvidenceItem>', '-confidenceLevel(List<RagViews.DocumentHit>, double, double, long, boolean): String', '-insufficient(List<RagViews.DocumentHit>, double, double, long): boolean', '-resolveVectorMinScore(Double, EmbeddingResult): double', '…（其余私有方法略）'] },
  { id: 'qu', name: 'QueryUnderstandingService', x: 40, y: 90, minW: 380,
    fields: ['-entityRecognizer: EntityRecognizer', '-dictionary: KnowledgeDictionary', '-properties: RagProperties'],
    methods: ['+understand(String): QueryUnderstanding'] },
  { id: 'quRec', name: 'QueryUnderstanding', stereo: '«record»', x: 40, y: 250, minW: 320, noMethods: true,
    fields: ['original: String', 'cleaned: String', 'rewritten: String', 'entities: List<RagViews.EntityItem>', 'expansions: List<String>'] },
  { id: 'recog', name: 'EntityRecognizer', x: 40, y: 440, minW: 360,
    fields: ['-dictionary: KnowledgeDictionary'],
    methods: ['+recognize(String): List<RagViews.EntityItem>'] },
  { id: 'guard', name: 'DrugEntityGuard', x: 40, y: 590, minW: 380, maxW: 440,
    fields: ['-dictionary: KnowledgeDictionary'],
    methods: ['+isOutOfKnowledgeDrug(String, List<RagViews.EntityItem>, List<RagViews.DocumentHit>): boolean'] },
  { id: 'graph', name: 'RagGraphEnhancer', x: 40, y: 760, minW: 380, maxW: 440,
    fields: ['-knowledgeQueryService: KnowledgeQueryService', '-dictionary: KnowledgeDictionary'],
    methods: ['+enhance(List<RagViews.EntityItem>, boolean): List<RagViews.RelationItem>'] },
  { id: 'conflict', name: 'ConflictDetector', x: 40, y: 930, minW: 360, maxW: 440,
    fields: [],
    methods: ['+detect(List<RagViews.DocumentHit>, List<RagViews.EntityItem>): Result'] },
  { id: 'confRes', name: 'Result', stereo: '«record»', x: 40, y: 1070, minW: 240, noMethods: true,
    fields: ['detected: boolean', 'notes: List<String>'] },
  { id: 'bm25', name: 'Bm25Retriever', x: 640, y: 480, minW: 460, maxW: 500,
    fields: ['-documentMapper: RagDocumentMapper', '-chunkMapper: RagChunkMapper', '-sourceMapper: KnowledgeSourceMapper', '-tokenizer: ChineseTokenizer', '-properties: RagProperties', '-index: IndexSnapshot {volatile}'],
    methods: ['+warmup(): int', '+invalidate(): void', '+retrieve(QueryUnderstanding, int, RagSearchFilter): List<RetrievalHit>'] },
  { id: 'index', name: 'Bm25Index', x: 640, y: 740, minW: 420,
    fields: ['-documents: List<Document>', '-documentFrequency: Map<String, Integer>', '-averageLength: double', '-k1: double', '-b: double'],
    methods: ['+size(): int', '+score(List<String>): Map<Long, Double>'] },
  { id: 'tok', name: 'ChineseTokenizer', x: 640, y: 980, minW: 280,
    fields: [], methods: ['+tokenize(String): List<String>'] },
  { id: 'filter', name: 'RagSearchFilter', stereo: '«record»', x: 640, y: 1110, minW: 320,
    fields: ['docType: String', 'drugId: Long', 'includeUnreviewed: boolean'],
    methods: ['+accepts(RagDocument): boolean'] },
  { id: 'vector', name: 'VectorRetriever', x: 1180, y: 480, minW: 460, maxW: 500,
    fields: ['-snapshot: VectorSnapshot {volatile}', '-properties: RagProperties', '…（3 个 Mapper 与 ObjectMapper 略）'],
    methods: ['+warmup(): int', '+invalidate(): void', '+retrieve(EmbeddingResult, List<RagViews.EntityItem>, int, RagSearchFilter, Double): List<RetrievalHit>', '-cosine(float[], float[]): double'] },
  { id: 'rrf', name: 'RrfFusionService', x: 1180, y: 730, minW: 460, maxW: 510,
    fields: ['-properties: RagProperties'],
    methods: ['+fuse(List<RetrievalHit>, List<RetrievalHit>, int): List<FusedHit>', '+fuse(List<RetrievalHit>, List<RetrievalHit>, int, boolean): List<FusedHit>'] },
  { id: 'hit', name: 'RetrievalHit', stereo: '«record · 节选»', x: 1180, y: 900, minW: 300, noMethods: true,
    fields: ['chunkId: Long', 'documentId: Long', 'title: String', 'docType: String', 'sourceName: String', 'sourceType: String', 'reviewStatus: String', 'content: String', 'snippet: String', 'bm25Score: double', 'vectorScore: double', 'matchedEntities: List<String>', '…（其余 12 个组件略）'] },
  { id: 'fused', name: 'FusedHit', stereo: '«record»', x: 1180, y: 1230, minW: 320, noMethods: true,
    fields: ['hit: RetrievalHit', 'score: double', 'bm25Score: double', 'vectorScore: double', 'retrievalSources: List<String>', 'matchedEntities: List<String>'] },
  { id: 'embRes', name: 'EmbeddingResult', stereo: '«record»', x: 1720, y: 90, minW: 300, noMethods: true,
    fields: ['vector: float[]', 'model: String', 'version: String', 'dimension: int', 'provider: String', 'fallback: boolean'] },
  { id: 'embSvc', name: 'EmbeddingService', x: 1720, y: 310, minW: 420, maxW: 460,
    fields: ['-properties: RagProperties', '-localProvider: LocalHashEmbeddingProvider', '-remoteProvider: OpenAiCompatibleEmbeddingProvider'],
    methods: ['+remoteConfigured(): boolean', '+configuredModel(): String', '+configuredVersion(): String', '+configuredDimension(): int', '+embedDocuments(List<String>): List<EmbeddingResult>', '+embedDocumentsStrict(List<String>): List<EmbeddingResult>', '+embedQuery(String): EmbeddingResult', '+toJson(float[]): String'] },
  { id: 'embProv', name: 'EmbeddingProvider', stereo: '«interface»', x: 1720, y: 620, minW: 400,
    fields: [],
    methods: ['+name(): String', '+version(): String', '+dimension(): int', '+embed(String): float[]', '+embedBatch(List<String>): List<float[]>'] },
  { id: 'local', name: 'LocalHashEmbeddingProvider', x: 1560, y: 880, minW: 340, maxW: 380,
    fields: ['§+MODEL: String', '§+VERSION: String', '-tokenizer: ChineseTokenizer'],
    methods: ['+name(): String', '+version(): String', '+dimension(): int', '+embed(String): float[]', '+embedBatch(List<String>): List<float[]>'] },
  { id: 'remote', name: 'OpenAiCompatibleEmbeddingProvider', x: 1960, y: 880, minW: 380, maxW: 420,
    fields: ['-properties: RagProperties', '-restClient: RestClient'],
    methods: ['+available(): boolean', '+name(): String', '+version(): String', '+dimension(): int', '+embed(String): float[]', '+embedBatch(List<String>): List<float[]>'] },
  { id: 'doc', name: 'RagDocument', stereo: '«entity · ai_rag_document · 节选»', x: 1560, y: 1130, minW: 300, noMethods: true,
    fields: ['-documentId: Long', '-documentTitle: String', '-sourceId: Long', '-docType: String', '-applicableDrugId: Long', '-publishDate: LocalDate', '-revisionDate: LocalDate', '-version: String', '-reviewStatus: String', '-cleanText: String', '…（其余 15 个字段略）'] },
  { id: 'chunk', name: 'RagChunk', stereo: '«entity · ai_rag_chunk · 节选»', x: 1960, y: 1130, minW: 300, noMethods: true,
    fields: ['-chunkId: Long', '-documentId: Long', '-chunkNo: Integer', '-content: String', '-contentHash: String', '-charCount: Integer', '-tokenCount: Integer', '-embeddingJson: String', '-embeddingModel: String', '-embeddingDim: Integer', '…（其余 5 个字段略）'] },
];
const p2edges = [
  { from: 'search', to: 'qu', type: 'dep', exit: [0, 0.15], entry: [1, 0.5] },
  { from: 'search', to: 'embSvc', type: 'dep', exit: [1, 0.2], entry: [0, 0.3], points: [[1680, 150], [1680, 380]] },
  { from: 'search', to: 'bm25', type: 'dep', exit: [0.3, 1], entry: [0.3, 0] },
  { from: 'search', to: 'vector', type: 'dep', exit: [0.75, 1], entry: [0.25, 0], points: [[1060, 445], [1295, 445]] },
  { from: 'search', to: 'rrf', type: 'dep', exit: [0.95, 1], entry: [0, 0.5], points: [[1145, 430], [1145, 796]] },
  { from: 'search', to: 'graph', type: 'dep', exit: [0, 0.6], entry: [1, 0.5], points: [[545, 280], [545, 810]] },
  { from: 'search', to: 'conflict', type: 'dep', exit: [0, 0.75], entry: [1, 0.5], points: [[520, 330], [520, 965]] },
  { from: 'search', to: 'guard', type: 'dep', exit: [0, 0.45], entry: [1, 0.5], points: [[570, 230], [570, 635]] },
  { from: 'qu', to: 'recog', type: 'dep', exit: [0, 0.5], entry: [0, 0.5], points: [[20, 140], [20, 480]] },
  { from: 'qu', to: 'quRec', type: 'nested', exit: [0.5, 1], entry: [0.5, 0] },
  { from: 'bm25', to: 'index', type: 'assoc', label: '«索引»', exit: [0.3, 1], entry: [0.3, 0] },
  { from: 'bm25', to: 'tok', type: 'dep', exit: [0, 0.8], entry: [0, 0.5], points: [[620, 630], [620, 1010]] },
  { from: 'bm25', to: 'filter', type: 'nested', exit: [0, 0.5], entry: [0, 0.5], points: [[595, 570], [595, 1170]] },
  { from: 'bm25', to: 'hit', type: 'dep', exit: [1, 0.3], entry: [0, 0.2], points: [[1172, 539], [1172, 940]] },
  { from: 'vector', to: 'hit', type: 'dep', exit: [0.05, 1], entry: [0, 0.5], points: [[1203, 690], [1158, 690], [1158, 1010]] },
  { from: 'rrf', to: 'fused', type: 'dep', exit: [0.7, 1], entry: [1, 0.5], points: [[1520, 880], [1520, 1313]] },
  { from: 'fused', to: 'hit', type: 'comp', label: '1', exit: [0.5, 0], entry: [0.5, 1] },
  { from: 'embSvc', to: 'embRes', type: 'dep', exit: [0.5, 0], entry: [0.5, 1] },
  { from: 'embSvc', to: 'local', type: 'assoc', exit: [0, 0.6], entry: [0, 0.3], points: [[1699, 456], [1699, 940]] },
  { from: 'embSvc', to: 'remote', type: 'assoc', exit: [1, 0.5], entry: [1, 0.5], points: [[2380, 432], [2380, 978]] },
  { from: 'local', to: 'embProv', type: 'impl', exit: [0.3, 0], entry: [0.2, 1], points: [[1662, 845], [1800, 845]] },
  { from: 'remote', to: 'embProv', type: 'impl', exit: [0.5, 0], entry: [0.8, 1], points: [[2150, 845], [2040, 845]] },
  { from: 'conflict', to: 'confRes', type: 'nested', exit: [0.5, 1], entry: [0.5, 0] },
  { from: 'doc', to: 'chunk', type: 'comp', label: '1..*', exit: [1, 0.3], entry: [0, 0.3] },
];
const p2notes = [{ x: 40, y: 1230, w: 560, h: 110, text: '跨页依赖：KnowledgeSearchTool（页1）调用 search()；RagGraphEnhancer → KnowledgeQueryService（知识图谱模块）；Bm25Retriever / VectorRetriever 读取 ai_rag_document / ai_rag_chunk（图中节选实体）。LocalHashEmbeddingProvider 复用 ChineseTokenizer 分词（字段可见）。' }];

// ================= 页3：LLM 服务与会话子系统 =================
const p3nodes = [
  { id: 'llm', name: 'LlmService', x: 560, y: 90, minW: 460,
    fields: ['-provider: LlmProvider', '-properties: LlmProperties', '-usageRecorder: LlmUsageRecorder'],
    methods: ['+available(): boolean', '+providerName(): String', '+model(): String', '+chat(List<LlmTurn>): LlmReply', '+stream(List<LlmTurn>, StreamSink): StreamHandle'] },
  { id: 'prov', name: 'LlmProvider', stereo: '«interface»', x: 560, y: 330, minW: 460,
    fields: [],
    methods: ['+name(): String', '+model(): String', '+available(): boolean', '+chat(List<LlmTurn>): LlmReply', '+stream(List<LlmTurn>, StreamSink): StreamHandle'] },
  { id: 'sink', name: 'StreamSink', stereo: '«interface»', x: 1120, y: 370, minW: 340,
    fields: [],
    methods: ['+onDelta(String): void', '+onFinish(String): void', '+onError(LlmException): void', '+onUsage(LlmUsage): void {default}'] },
  { id: 'deepseek', name: 'DeepSeekLlmProvider', x: 560, y: 560, minW: 460,
    fields: ['-properties: LlmProperties', '-objectMapper: ObjectMapper', '-streamExecutor: ExecutorService'],
    methods: ['+name(): String', '+model(): String', '+available(): boolean', '+chat(List<LlmTurn>): LlmReply', '+stream(List<LlmTurn>, StreamSink): StreamHandle'] },
  { id: 'prompts', name: 'PromptRegistry', x: 40, y: 90, minW: 400, maxW: 440,
    fields: ['§+SYSTEM: String', '§+AGENT: String', '§+GENERAL_KNOWLEDGE: String', '§+EMERGENCY: String', '…（另 4 个模板常量略）', '-prompts: Map<String, String>'],
    methods: ['+template(String): String', '+systemPrompt(): String', '+render(String, Map<String, String>): String'] },
  { id: 'turn', name: 'LlmTurn', stereo: '«record»', x: 40, y: 360, minW: 300,
    fields: ['role: String', 'content: String'],
    methods: ['§+system(String): LlmTurn', '§+user(String): LlmTurn', '§+assistant(String): LlmTurn'] },
  { id: 'reply', name: 'LlmReply', stereo: '«record»', x: 40, y: 580, minW: 300, noMethods: true,
    fields: ['content: String', 'finishReason: String', 'model: String', 'usage: LlmUsage'] },
  { id: 'usage', name: 'LlmUsage', stereo: '«record»', x: 40, y: 760, minW: 280, noMethods: true,
    fields: ['promptTokens: Integer', 'completionTokens: Integer', 'totalTokens: Integer'] },
  { id: 'close', name: 'AutoCloseable', stereo: '«JDK · interface»', x: 1700, y: 90, minW: 200,
    fields: [], methods: ['+close(): void'] },
  { id: 'handle', name: 'StreamHandle', x: 1120, y: 210, minW: 340,
    fields: ['-inputStream: InputStream'],
    methods: ['§+none(): StreamHandle', '+active(): boolean', '+inputStream(): InputStream', '+close(): void'] },
  { id: 'recorder', name: 'LlmUsageRecorder', x: 1120, y: 560, minW: 420, maxW: 480,
    fields: ['-mapper: AiLlmUsageMapper'],
    methods: ['§+disabled(): LlmUsageRecorder', '+record(LlmUsageContext.Context, String, String, LlmUsage, Long, long): void'] },
  { id: 'usageEnt', name: 'AiLlmUsage', stereo: '«entity · ai_llm_usage»', x: 1120, y: 760, minW: 300, noMethods: true,
    fields: ['-usageId: Long', '-conversationId: Long', '-userId: Long', '-purpose: String', '-provider: String', '-model: String', '-promptTokens: Integer', '-completionTokens: Integer', '-totalTokens: Integer', '-firstTokenMs: Long', '-elapsedMs: Integer', '-createdAt: LocalDateTime'] },
  { id: 'convSvc', name: 'ConversationService', x: 40, y: 1060, minW: 520, maxW: 580,
    fields: ['§+MAX_PAGE_SIZE: int', '§+MAX_CONTEXT_MESSAGES: int', '§+MAX_CONTEXT_CHARS: int', '-conversationMapper: AiConversationMapper', '-messageMapper: AiConversationMessageMapper', '-objectMapper: ObjectMapper'],
    methods: ['+create(Long, String): ConversationViews.ConversationView', '+list(Long, int, int): PageView<ConversationViews.ConversationView>', '+messages(Long, Long, int, int): PageView<ConversationViews.MessageView>', '+end(Long, Long): void', '+contextTurns(Long): List<LlmTurn>', '+append(Long, AiConversationMessage): void', '+requireOwned(Long, Long): AiConversation', '+setTitleFromFirstMessage(Long, String): void', '+writeJson(Object): String'] },
  { id: 'convEnt', name: 'AiConversation', stereo: '«entity · ai_conversation»', x: 680, y: 1060, minW: 300, noMethods: true,
    fields: ['-conversationId: Long', '-userId: Long', '-title: String', '-recordStatus: Integer', '-messageCount: Integer', '-createdAt: LocalDateTime', '-updatedAt: LocalDateTime'] },
  { id: 'msgEnt', name: 'AiConversationMessage', stereo: '«entity · ai_conversation_message · 节选»', x: 1060, y: 1060, minW: 360, noMethods: true,
    fields: ['-messageId: Long', '-conversationId: Long', '-role: String', '-content: String', '-citationsJson: String', '-riskResultJson: String', '-evidenceJson: String', '-toolCallsJson: String', '-warning: String', '-llmProvider: String', '-llmModel: String', '-answerSource: String', '-fallback: Integer', '…（其余 6 个字段略）'] },
];
const p3edges = [
  { from: 'deepseek', to: 'prov', type: 'impl', exit: [0.5, 0], entry: [0.5, 1] },
  { from: 'prov', to: 'sink', type: 'nested', exit: [1, 0.6], entry: [0, 0.6] },
  { from: 'llm', to: 'prov', type: 'assoc', label: '-provider 1', exit: [0.5, 1], entry: [0.5, 0] },
  { from: 'llm', to: 'sink', type: 'dep', exit: [1, 0.3], entry: [0, 0.2], points: [[1080, 140], [1080, 395]] },
  { from: 'llm', to: 'reply', type: 'dep', exit: [0, 0.7], entry: [1, 0.5], points: [[520, 200], [520, 635]] },
  { from: 'llm', to: 'turn', type: 'dep', exit: [0, 0.4], entry: [1, 0.5], points: [[500, 155], [500, 430]] },
  { from: 'llm', to: 'handle', type: 'dep', exit: [1, 0.7], entry: [0, 0.5] },
  { from: 'llm', to: 'recorder', type: 'assoc', label: '-usageRecorder', exit: [1, 0.15], entry: [1, 0.5], points: [[1620, 115], [1620, 620]] },
  { from: 'deepseek', to: 'handle', type: 'dep', label: '«creates»', exit: [1, 0.4], entry: [0.5, 1], points: [[1060, 625], [1060, 350], [1290, 350]] },
  { from: 'reply', to: 'usage', type: 'comp', label: '1', exit: [0.5, 1], entry: [0.5, 0] },
  { from: 'recorder', to: 'usageEnt', type: 'dep', label: '«记账»', exit: [0.5, 1], entry: [0.5, 0] },
  { from: 'handle', to: 'close', type: 'impl', exit: [0.5, 0], entry: [0.5, 1], points: [[1290, 190], [1800, 190]] },
  { from: 'convSvc', to: 'turn', type: 'dep', label: '«contextTurns»', exit: [0, 0.3], entry: [0, 0.5], points: [[20, 1140], [20, 430]] },
  { from: 'convSvc', to: 'convEnt', type: 'assoc', label: '«管理»', exit: [1, 0.3], entry: [0, 0.5] },
  { from: 'convSvc', to: 'msgEnt', type: 'assoc', label: '«append»', exit: [1, 0.8], entry: [0, 0.5], points: [[980, 1275], [980, 1190]] },
  { from: 'convEnt', to: 'msgEnt', type: 'comp', label: '1..*', exit: [1, 0.3], entry: [0, 0.3] },
];
const p3notes = [{ x: 680, y: 1330, w: 700, h: 90, text: '跨页依赖：AgentOrchestrator（页1）注入 LlmService / PromptRegistry / ConversationService；ConversationService 持久化 ai_conversation / ai_conversation_message；LlmUsageRecorder 写入 ai_llm_usage（V010 迁移新增表）。' }];

// ---------- 输出 ----------
const pages = [
  pageXml('第1页-Agent调度与工具', 'AI Agent 调度与工具子系统类图（com.hnucm.allergy.agent）', LEGEND, p1nodes, p1edges, p1notes),
  pageXml('第2页-混合RAG检索', '混合 RAG 检索子系统类图（com.hnucm.allergy.rag）', LEGEND, p2nodes, p2edges, p2notes),
  pageXml('第3页-LLM服务与会话', 'LLM 服务与会话子系统类图（com.hnucm.allergy.llm / conversation）', LEGEND, p3nodes, p3edges, p3notes),
];
const xml = `<mxfile host="app.diagrams.net" type="device">${pages.join('')}</mxfile>`;
fs.writeFileSync(path.join(root, 'docs/design/CLASS_DIAGRAM.drawio'), xml, 'utf8');
console.log('已生成 docs/design/CLASS_DIAGRAM.drawio（3 页）');
