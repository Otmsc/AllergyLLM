// 生成三页基础 UML 类图（docs/design/UML_CLASS_BASIC3.drawio，DEC-075）。
// 参照用户提供的课程画法：浅蓝类框 / 绿色接口 / 紫色信息框（学号/作者/完成日期）、
// 等宽字体成员、正交折线 + 标准 UML 箭头（空心三角泛化 / 虚线依赖 / 空心菱形聚合 / 实心菱形组合）。
// 页1 后端登录认证链路；页2 后端药品查询链路；页3 前端 AI 助手请求链路。
// 所有类、字段、方法签名逐一核对自真实源码（2026-12-15），不虚构成员。
// 用法：node scripts/generate_uml_basic3_drawio.mjs
// 导出：& "D:\draw\draw.io\draw.io.exe" -x -f png -s 2 -p <1|2|3> --no-sandbox -o <out.png> docs/design/UML_CLASS_BASIC3.drawio
//（新版 draw.io 页码从 1 开始，-p 0 报 Invalid page index）
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const esc = (s) => String(s ?? '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
const labelW = (s) => [...s].reduce((w, ch) => w + (/[\u0000-\u00ff]/.test(ch) ? 6.6 : 12), 0);

const LINE_H = 16, HR_H = 12, NAME_H = 20, STEREO_H = 15, PAD = 12;
function wrapLine(text, maxW) {
  if (labelW(text) <= maxW) return [text];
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
  let html = `<font face="Courier New">${esc(text)}</font>`;
  if (isStatic) html = `<u>${html}</u>`;
  if (isEllipsis) html = `<font color="#888888"><i>${html}</i></font>`;
  return html;
}
// kind: class=浅蓝 / interface=绿 / info=紫
const KIND_STYLE = {
  class: 'fillColor=#DAE8FC;strokeColor=#6C8EBF;',
  interface: 'fillColor=#D5E8D4;strokeColor=#82B366;',
  info: 'fillColor=#E1D5E7;strokeColor=#9673A6;',
};
function makeNode(n) {
  const maxW = n.maxW ?? 470;
  const wrapAll = (arr) => arr.flatMap((l) => wrapLine(l.startsWith('§') ? l.slice(1) : l, maxW - 26).map((seg) => (l.startsWith('§') ? '§' : '') + seg));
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
  return { ...n, w, h, value };
}
const nodeStyle = (kind) => `rounded=1;arcSize=6;whiteSpace=wrap;html=1;verticalAlign=top;align=left;spacingLeft=8;spacingRight=8;spacingTop=4;spacingBottom=4;${KIND_STYLE[kind ?? 'class']}fontSize=11;fontFamily=Helvetica;`;

// UML 边：gen=泛化(实线空心三角)；dep=依赖(虚线开箭头)；
// agg=聚合(空心菱形，构造注入共享 Bean)；comp=组合(实心菱形，record 组件)。
const edgeStyles = {
  gen: 'endArrow=block;endFill=0;dashed=0;',
  dep: 'endArrow=open;dashed=1;',
  agg: 'startArrow=diamondThin;startFill=0;endArrow=open;',
  comp: 'startArrow=diamondThin;startFill=1;endArrow=open;',
};
function edgeXml(e, i) {
  let style = 'edgeStyle=orthogonalEdgeStyle;rounded=0;html=1;fontSize=10;strokeColor=#444444;' + edgeStyles[e.type];
  if (e.exit) style += `exitX=${e.exit[0]};exitY=${e.exit[1]};exitDx=0;exitDy=0;`;
  if (e.entry) style += `entryX=${e.entry[0]};entryY=${e.entry[1]};entryDx=0;entryDy=0;`;
  const pts = (e.points ?? []).map(([x, y]) => `<mxPoint x="${x}" y="${y}"/>`).join('');
  const geo = `<mxGeometry relative="1" as="geometry">${pts ? `<Array as="points">${pts}</Array>` : ''}</mxGeometry>`;
  const attrs = [`id="e${i}"`, `style="${esc(style)}"`, 'edge="1"', 'parent="1"', `source="${e.from}"`, `target="${e.to}"`];
  if (e.label) attrs.push(`value="${esc(e.label)}"`);
  return `<mxCell ${attrs.join(' ')}>${geo}</mxCell>`;
}
function infoBox(title, x, y) {
  const value = `<div style="text-align:center;"><font style="font-size:10px">类图信息</font><br/><b><font style="font-size:12px">${esc(title)}</font></b></div><hr size="1"/><div style="text-align:left;font-size:11px;"><font face="Courier New">学号　202401020204</font><br/><font face="Courier New">作者　龚权辉</font><br/><font face="Courier New">日期　2026-12-15</font></div>`;
  return { id: 'info', name: title, kind: 'info', x, y, w: 300, h: 118, value, fixed: true };
}
function pageXml(name, title, legend, nodes, edges, notes) {
  const built = nodes.map((n) => n.fixed ? n : makeNode(n));
  const byId = Object.fromEntries(built.map((n) => [n.id, n]));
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
    cells.push(`<mxCell id="${n.id}" value="${esc(n.value)}" style="${nodeStyle(n.kind)}" vertex="1" parent="1"><mxGeometry x="${n.x}" y="${n.y}" width="${Math.round(n.w)}" height="${Math.round(n.h)}" as="geometry"/></mxCell>`);
  }
  edges.forEach((e, i) => cells.push(edgeXml(e, i)));
  (notes ?? []).forEach((nt, i) => {
    cells.push(`<mxCell id="note${i}" value="${esc(nt.text)}" style="shape=note;whiteSpace=wrap;html=1;fontSize=11;align=left;spacing=8;fillColor=#FFF9E6;strokeColor=#B3A26B;" vertex="1" parent="1"><mxGeometry x="${nt.x}" y="${nt.y}" width="${nt.w}" height="${nt.h}" as="geometry"/></mxCell>`);
  });
  const maxX = Math.max(...built.map((n) => n.x + n.w), ...(notes ?? []).map((n) => n.x + n.w)) + 60;
  const maxY = Math.max(...built.map((n) => n.y + n.h), ...(notes ?? []).map((n) => n.y + n.h)) + 60;
  return `<diagram id="${esc(name)}" name="${esc(name)}"><mxGraphModel dx="1400" dy="900" grid="0" gridSize="10" guides="1" tooltips="1" connect="1" arrows="1" fold="1" page="0" pageScale="1" pageWidth="${Math.round(maxX)}" pageHeight="${Math.round(maxY)}" math="0" shadow="0"><root><mxCell id="0"/><mxCell id="1" parent="0"/>${cells.join('')}</root></mxGraphModel></diagram>`;
}
const LEGEND = '空心菱形=聚合（构造注入共享 Bean， multiplicity 1）；实心菱形=组合（record 组件）；实线空心三角=泛化（接口继承）；虚线开箭头=依赖（«use» / «create» / «bind» / «import»）；绿底=接口；下划线=静态；…=节选省略';

// ---------- 页1 后端登录认证链路（签名核对自 user/security/mapper/common 包） ----------
const DY = 150; // 顶部留给信息框
const p1nodes = [
  infoBox('后端登录认证链路', 620, 84),
  { id: 'authCtrl', name: 'AuthController', stereo: '«@RestController · /api/auth»', x: 60, y: 100 + DY, minW: 340,
    fields: ['-authService: AuthService'],
    methods: ['+register(RegisterRequest): ApiResponse<UserView>', '+login(LoginRequest): ApiResponse<LoginResponse>'] },
  { id: 'regReq', name: 'RegisterRequest', stereo: '«record»', x: 60, y: 380 + DY, noMethods: true,
    fields: ['username: String', 'password: String', 'phone: String', 'email: String'] },
  { id: 'loginReq', name: 'LoginRequest', stereo: '«record»', x: 60, y: 560 + DY, noMethods: true,
    fields: ['username: String', 'password: String'] },
  { id: 'apiResp', name: 'ApiResponse<T>', stereo: '«record»', x: 60, y: 720 + DY, minW: 300,
    fields: ['code: int', 'message: String', 'data: T'],
    methods: ['§+ok(T): ApiResponse<T>', '§+ok(): ApiResponse<Void>', '§+error(int, String): ApiResponse<T>'] },
  { id: 'authSvc', name: 'AuthService', stereo: '«@Service»', x: 620, y: 100 + DY, minW: 340,
    fields: ['-userMapper: SysUserMapper', '-passwordEncoder: PasswordEncoder', '-jwtUtil: JwtUtil'],
    methods: ['+register(RegisterRequest): UserView', '+login(LoginRequest): LoginResponse', '+me(Long): UserView', '-assertUnique(String, SFunction, String): void', '-blankToNull(String): String'] },
  { id: 'userMapper', name: 'SysUserMapper', stereo: '«interface · @MapperScan 扫描»', kind: 'interface', x: 620, y: 440 + DY, minW: 300,
    methods: ['…（空接口，CRUD 全部继承 BaseMapper）'] },
  { id: 'baseMapper', name: 'BaseMapper<T>', stereo: '«interface · MyBatis-Plus»', kind: 'interface', x: 620, y: 620 + DY, minW: 320,
    methods: ['+selectById(Serializable): T', '+insert(T): int', '+updateById(T): int', '+selectOne(Wrapper<T>): T', '+selectCount(Wrapper<T>): Long', '…（其余 CRUD 略）'] },
  { id: 'sysUser', name: 'SysUser', stereo: '«entity · @TableName("sys_user")»', x: 620, y: 900 + DY, minW: 300,
    fields: ['-userId: Long  «@TableId AUTO»', '-username: String', '-passwordHash: String', '-phone: String', '-email: String', '-roleCode: String', '-accountStatus: Integer', '-lastLoginAt: LocalDateTime', '-createdAt: LocalDateTime', '-updatedAt: LocalDateTime'],
    methods: ['…（Lombok @Data 生成 getter/setter）'] },
  { id: 'jwtUtil', name: 'JwtUtil', stereo: '«@Component»', x: 1240, y: 100 + DY, minW: 320,
    fields: ['-key: SecretKey', '-expireSeconds: long'],
    methods: ['+generate(Long, String, String): String', '+parse(String): AuthUser', '+expireSeconds(): long', '+key(): SecretKey'] },
  { id: 'authUser', name: 'AuthUser', stereo: '«record»', x: 1240, y: 380 + DY, noMethods: true,
    fields: ['userId: Long', 'username: String', 'roleCode: String'] },
  { id: 'pwdEnc', name: 'PasswordEncoder', stereo: '«interface · Spring Security»', kind: 'interface', x: 1240, y: 560 + DY, minW: 320,
    methods: ['+encode(CharSequence): String', '+matches(CharSequence, String): boolean'] },
  { id: 'userView', name: 'UserView', stereo: '«record»', x: 1240, y: 740 + DY, minW: 300,
    fields: ['userId: Long', 'username: String', 'phone: String', 'email: String', 'roleCode: String', 'accountStatus: Integer', 'lastLoginAt: LocalDateTime'],
    methods: ['§+from(SysUser): UserView'] },
  { id: 'loginResp', name: 'LoginResponse', stereo: '«record»', x: 1240, y: 1040 + DY, minW: 320,
    fields: ['token: String', 'expiresIn: long', 'user: UserView'],
    methods: ['§+of(String, long, SysUser): LoginResponse'] },
];
const shift = (pts) => pts.map(([x, y]) => [x, y + DY]);
const p1edges = [
  { from: 'authCtrl', to: 'authSvc', type: 'agg', label: '1', exit: [1, 0.5], entry: [0, 0.5] },
  { from: 'authCtrl', to: 'regReq', type: 'dep', label: '«use»', exit: [0.5, 1], entry: [0.5, 0] },
  { from: 'authCtrl', to: 'loginReq', type: 'dep', label: '«use»', exit: [0, 0.7], entry: [0, 0.5], points: shift([[35, 205], [35, 610]]) },
  { from: 'authCtrl', to: 'apiResp', type: 'dep', label: '«use»', exit: [0, 0.9], entry: [0, 0.5], points: shift([[15, 235], [15, 805]]) },
  { from: 'authSvc', to: 'userMapper', type: 'agg', label: '1', exit: [0.5, 1], entry: [0.5, 0] },
  { from: 'authSvc', to: 'jwtUtil', type: 'agg', label: '1', exit: [1, 0.2], entry: [0, 0.5] },
  { from: 'authSvc', to: 'pwdEnc', type: 'agg', label: '1', exit: [1, 0.6], entry: [0, 0.5], points: shift([[1180, 238], [1180, 615]]) },
  { from: 'authSvc', to: 'userView', type: 'dep', label: '«create»', exit: [1, 0.8], entry: [0, 0.3], points: shift([[1080, 284], [1080, 810]]) },
  { from: 'authSvc', to: 'loginResp', type: 'dep', label: '«create»', exit: [1, 0.95], entry: [0, 0.3], points: shift([[1120, 318], [1120, 1082]]) },
  { from: 'authSvc', to: 'sysUser', type: 'dep', label: '«use»', exit: [0, 0.8], entry: [0, 0.3], points: shift([[540, 284], [540, 984]]) },
  { from: 'userMapper', to: 'baseMapper', type: 'gen', label: 'extends', exit: [0.5, 1], entry: [0.5, 0] },
  { from: 'userMapper', to: 'sysUser', type: 'dep', label: '«bind» T=SysUser', exit: [1, 0.5], entry: [1, 0.25], points: shift([[1000, 485], [1000, 970]]) },
  { from: 'jwtUtil', to: 'authUser', type: 'dep', label: '«create»', exit: [0.5, 1], entry: [0.5, 0] },
  { from: 'loginResp', to: 'userView', type: 'comp', label: 'user 1', exit: [0.5, 0], entry: [0.5, 1] },
  { from: 'userView', to: 'sysUser', type: 'dep', label: '«use» from()', exit: [0, 0.7], entry: [1, 0.6], points: shift([[1160, 901], [1160, 1068]]) },
];
const p1notes = [{ x: 60, y: 1040 + DY, w: 500, h: 120, text: '说明：SysUserMapper 为空接口（无 @Mapper 注解，靠启动类 @MapperScan 扫描），CRUD 全部继承 BaseMapper<SysUser>；PasswordEncoder 由 SecurityConfig 以 @Bean 装配 BCryptPasswordEncoder；SysUser getter/setter 由 Lombok @Data 生成（省略）。聚合=Spring 构造注入共享单例 Bean。' }];

// ---------- 页2 后端药品查询链路（签名核对自 knowledge/mapper/common 包） ----------
const p2nodes = [
  infoBox('后端药品查询链路', 620, 84),
  { id: 'drugCtrl', name: 'DrugController', stereo: '«@RestController · /api/drugs»', x: 60, y: 250, minW: 360, maxW: 520,
    fields: ['-drugService: DrugService'],
    methods: ['+search(String, int, int): ApiResponse<PageView<DrugSummaryView>>', '+registry(int, int, String): ApiResponse<PageView<DrugSummaryView>>', '+detail(Long): ApiResponse<DrugDetailView>'] },
  { id: 'ingestion', name: 'DrugIngestionService', stereo: '«@Service»', x: 60, y: 640, minW: 280,
    methods: ['+ingest(String): List<Long>'] },
  { id: 'drugSvc', name: 'DrugService', stereo: '«@Service»', x: 620, y: 250, minW: 360, maxW: 520,
    fields: ['§-MAX_PAGE_SIZE: int = 50', '-drugMapper: DrugMapper', '-drugAliasMapper: DrugAliasMapper', '-drugIngredientMapper: DrugIngredientMapper', '-ingredientMapper: IngredientMapper', '-drugSourceMapper: DrugSourceMapper', '-knowledgeSourceMapper: KnowledgeSourceMapper', '-ingestion: DrugIngestionService'],
    methods: ['+search(String, int, int): PageView<DrugSummaryView>', '+localSearch(String, int, int): PageView<DrugSummaryView>', '+registry(int, int): PageView<DrugSummaryView>', '+detail(Long): DrugDetailView'] },
  { id: 'drugMapper', name: 'DrugMapper', stereo: '«interface · @Mapper»', kind: 'interface', x: 620, y: 680, minW: 300,
    methods: ['…（空接口，CRUD 全部继承 BaseMapper）'] },
  { id: 'baseMapper', name: 'BaseMapper<T>', stereo: '«interface · MyBatis-Plus»', kind: 'interface', x: 620, y: 840, minW: 320,
    methods: ['+selectById(Serializable): T', '+insert(T): int', '+updateById(T): int', '+selectOne(Wrapper<T>): T', '+selectCount(Wrapper<T>): Long', '…（其余 CRUD 略）'] },
  { id: 'drug', name: 'Drug', stereo: '«entity · @TableName("drug")»', x: 620, y: 1120, minW: 300,
    fields: ['-drugId: Long', '-genericName: String', '-brandName: String', '-fullName: String', '-manufacturer: String', '-approvalNo: String', '-dosageForm: String', '-imageUrl: String', '…（共 20 字段，其余略）'],
    methods: ['…（Lombok @Data 生成 getter/setter）'] },
  { id: 'summaryView', name: 'DrugSummaryView', stereo: '«record»', x: 1240, y: 250, minW: 320,
    fields: ['drugId: Long', 'genericName: String', 'brandName: String', 'manufacturer: String', 'dosageForm: String', 'strength: String', 'imageUrl: String', 'labelVersion: String'],
    methods: ['§+from(Drug): DrugSummaryView'] },
  { id: 'detailView', name: 'DrugDetailView', stereo: '«record»', x: 1240, y: 600, minW: 340, maxW: 520,
    fields: ['drugId: Long', 'genericName: String', 'brandName: String', 'approvalNo: String', 'indications: String', 'contraindications: String', 'ingredients: List<IngredientItemView>', 'sources: List<SourceItemView>', '…（共 19 组件，其余略）'],
    methods: ['§+from(Drug, List, List): DrugDetailView'] },
  { id: 'pageView', name: 'PageView<T>', stereo: '«record»', x: 1240, y: 980, minW: 300, noMethods: true,
    fields: ['total: long', 'page: long', 'size: long', 'items: List<T>'] },
];
const p2edges = [
  { from: 'drugCtrl', to: 'drugSvc', type: 'agg', label: '1', exit: [1, 0.5], entry: [0, 0.3] },
  { from: 'drugSvc', to: 'ingestion', type: 'agg', label: '1', exit: [0, 0.7], entry: [1, 0.5] },
  { from: 'drugSvc', to: 'drugMapper', type: 'agg', label: '1', exit: [0.5, 1], entry: [0.5, 0] },
  { from: 'drugMapper', to: 'baseMapper', type: 'gen', label: 'extends', exit: [0.5, 1], entry: [0.5, 0] },
  { from: 'drugMapper', to: 'drug', type: 'dep', label: '«bind» T=Drug', exit: [1, 0.5], entry: [1, 0.2], points: [[1000, 725], [1000, 1170]] },
  { from: 'drugSvc', to: 'drug', type: 'dep', label: '«use»', exit: [0, 0.85], entry: [0, 0.3], points: [[575, 500], [575, 1195]] },
  { from: 'drugSvc', to: 'summaryView', type: 'dep', label: '«create»', exit: [1, 0.2], entry: [0, 0.3] },
  { from: 'drugSvc', to: 'detailView', type: 'dep', label: '«create»', exit: [1, 0.5], entry: [0, 0.3], points: [[1080, 400], [1080, 680]] },
  { from: 'drugSvc', to: 'pageView', type: 'dep', label: '«create»', exit: [1, 0.8], entry: [0, 0.5], points: [[1140, 490], [1140, 1040]] },
  { from: 'summaryView', to: 'drug', type: 'dep', label: '«use» from()', exit: [0, 0.8], entry: [1, 0.5], points: [[1190, 450], [1190, 1245]] },
  { from: 'detailView', to: 'drug', type: 'dep', label: '«use» from()', exit: [0, 0.8], entry: [1, 0.7], points: [[1215, 810], [1215, 1295]] },
];
const p2notes = [{ x: 60, y: 840, w: 480, h: 130, text: '说明：search 本地优先，未命中经 DrugIngestionService.ingest 外部回填后再查本地；registry 有 keyword 时走 localSearch。DrugService 构造注入 7 个依赖（6 Mapper + ingestion），图中聚合边仅画 drugMapper 与 ingestion 两条代表，其余见字段。Drug 共 20 字段、DrugDetailView 共 19 组件，节选以省略行标注。' }];

// ---------- 页3 前端 AI 助手请求链路（签名核对自 frontend/src） ----------
const p3nodes = [
  infoBox('前端 AI 助手请求链路', 620, 84),
  { id: 'riskCard', name: 'RiskResultCard.vue', stereo: '«component · 风险卡片»', x: 60, y: 250, minW: 240, noMethods: true, fields: [] },
  { id: 'evidence', name: 'EvidencePanel.vue', stereo: '«component · 证据面板»', x: 60, y: 420, minW: 240, noMethods: true, fields: [] },
  { id: 'confirm', name: 'ConfirmCard.vue', stereo: '«component · 确认写入»', x: 60, y: 590, minW: 240, noMethods: true, fields: [] },
  { id: 'view', name: 'AssistantView.vue', stereo: '«component · /assistant»', x: 620, y: 250, minW: 340,
    fields: ['-streaming: Ref<boolean>'],
    methods: ['+send(text)', '+stopGenerating()', '+regenerate(aiMessage)', '+retry(aiMessage)', '+confirmWrite(aiMessage)', '+loadConversations()', '+exportConversation()', '+selectConversation(conv)', '+newChat()', '+openHistory()'] },
  { id: 'ai', name: 'api/ai.js', stereo: '«module»', x: 1240, y: 250, minW: 360, maxW: 520,
    methods: ['+getAiStatus()', '+agentChat(data)', '+agentTools()', '+listAiConversations(page, size)', '+listAiMessages(convId, page, size)', '+deleteAiConversation(id)', '+agentChatStream(payload, callbacks): { abort() }', '+handleChunk(raw, callbacks)'] },
  { id: 'http', name: 'api/http.js', stereo: '«module»', x: 1240, y: 700, minW: 360, maxW: 520,
    fields: ['-http: AxiosInstance (baseURL /api, timeout 15000)', '-probeClient: AxiosInstance (timeout 2500)'],
    methods: ['+default: http', '+backendWait: object', '+navigation: object', '…（request 拦截器挂 Bearer；response 拦截器 401 分流 + 断连重试）'] },
  { id: 'md', name: 'utils/markdown.js', stereo: '«module»', x: 620, y: 760, minW: 320,
    methods: ['+renderMarkdown(text)  (marked + DOMPurify)', '+splitParagraphs(text)'] },
];
const p3edges = [
  { from: 'view', to: 'ai', type: 'dep', label: '«import»', exit: [1, 0.3], entry: [0, 0.3] },
  { from: 'ai', to: 'http', type: 'dep', label: '«import»', exit: [0.5, 1], entry: [0.5, 0] },
  { from: 'view', to: 'md', type: 'dep', label: '«import»', exit: [0.5, 1], entry: [0.5, 0] },
  { from: 'view', to: 'riskCard', type: 'dep', label: '«import»', exit: [0, 0.2], entry: [1, 0.5] },
  { from: 'view', to: 'evidence', type: 'dep', label: '«import»', exit: [0, 0.5], entry: [1, 0.5] },
  { from: 'view', to: 'confirm', type: 'dep', label: '«import»', exit: [0, 0.8], entry: [1, 0.5] },
];
const p3notes = [{ x: 60, y: 760, w: 480, h: 130, text: '说明：agentChatStream 用 fetch + AbortController 解析 SSE，返回 { abort() } 供 stopGenerating 中断；http.js 连接级失败经 backendWait 探测就绪后重试一次（BUG-047 修复）；三个子组件 props 未在本图展开（空栏），成员函数均核对自 AssistantView.vue script setup。' }];

const pages = [
  pageXml('页1-后端登录认证', '药安鉴基础类图 · 页1 后端登录认证链路（com.hnucm.allergy.user / security / mapper / common）', LEGEND, p1nodes, p1edges, p1notes),
  pageXml('页2-后端药品查询', '药安鉴基础类图 · 页2 后端药品查询链路（com.hnucm.allergy.knowledge / mapper / common）', LEGEND, p2nodes, p2edges, p2notes),
  pageXml('页3-前端助手链路', '药安鉴基础类图 · 页3 前端 AI 助手请求链路（frontend/src）', LEGEND, p3nodes, p3edges, p3notes),
];
const xml = `<mxfile host="app.diagrams.net" type="device">${pages.join('')}</mxfile>`;
fs.writeFileSync(path.join(root, 'docs/design/UML_CLASS_BASIC3.drawio'), xml, 'utf8');
console.log('已生成 docs/design/UML_CLASS_BASIC3.drawio（3 页）');
