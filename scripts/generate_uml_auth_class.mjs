// 生成单页标准 UML 类图（docs/design/UML_CLASS_AUTH.drawio，DEC-074）。
// 主题：登录认证链路。所有类、字段、方法签名逐一核对自 backend/src/main/java/com/hnucm/allergy
// 真实源码（user / user.dto / security / mapper / common 包），关系边对应真实构造注入、
// 接口继承、泛型绑定与静态工厂调用，不虚构成员。
// 用法：node scripts/generate_uml_auth_class.mjs
// 导出：& "D:\draw\draw.io\draw.io.exe" -x -f png -s 2 -p 1 --no-sandbox -o docs/design/UML_CLASS_AUTH.png docs/design/UML_CLASS_AUTH.drawio
//（新版 draw.io 页码从 1 开始，-p 0 报 Invalid page index，见 DEVELOPMENT_LOG DEC-046）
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
  let html = esc(text);
  if (isStatic) html = `<u>${html}</u>`;
  if (isEllipsis) html = `<font color="#888888"><i>${html}</i></font>`;
  return html;
}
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
  return { ...n, w, h, value, fields, methods };
}
const nodeStyle = (fill) => `rounded=0;whiteSpace=wrap;html=1;verticalAlign=top;align=left;spacingLeft=8;spacingRight=8;spacingTop=4;spacingBottom=4;fillColor=${fill ?? '#FFFFFF'};strokeColor=#333333;fontSize=11;fontFamily=Helvetica;`;

// UML 边：gen=泛化(实线空心三角)；impl=实现(虚线空心三角)；dep=依赖(虚线开箭头)；
// assoc=关联(实线开箭头)；comp=组合(实心菱形)。
const edgeStyles = {
  gen: 'endArrow=block;endFill=0;dashed=0;',
  impl: 'endArrow=block;endFill=0;dashed=1;',
  dep: 'endArrow=open;dashed=1;',
  assoc: 'endArrow=open;',
  comp: 'startArrow=diamondThin;startFill=1;endArrow=none;',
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
function pageXml(name, title, legend, nodes, edges, notes) {
  const built = nodes.map(makeNode);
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
    cells.push(`<mxCell id="${n.id}" value="${esc(n.value)}" style="${nodeStyle(n.fill)}" vertex="1" parent="1"><mxGeometry x="${n.x}" y="${n.y}" width="${Math.round(n.w)}" height="${Math.round(n.h)}" as="geometry"/></mxCell>`);
  }
  edges.forEach((e, i) => cells.push(edgeXml(e, i)));
  (notes ?? []).forEach((nt, i) => {
    cells.push(`<mxCell id="note${i}" value="${esc(nt.text)}" style="shape=note;whiteSpace=wrap;html=1;fontSize=11;align=left;spacing=8;fillColor=#FFF9E6;strokeColor=#B3A26B;" vertex="1" parent="1"><mxGeometry x="${nt.x}" y="${nt.y}" width="${nt.w}" height="${nt.h}" as="geometry"/></mxCell>`);
  });
  const maxX = Math.max(...built.map((n) => n.x + n.w), ...(notes ?? []).map((n) => n.x + n.w)) + 60;
  const maxY = Math.max(...built.map((n) => n.y + n.h), ...(notes ?? []).map((n) => n.y + n.h)) + 60;
  return `<diagram id="${esc(name)}" name="${esc(name)}"><mxGraphModel dx="1400" dy="900" grid="0" gridSize="10" guides="1" tooltips="1" connect="1" arrows="1" fold="1" page="0" pageScale="1" pageWidth="${Math.round(maxX)}" pageHeight="${Math.round(maxY)}" math="0" shadow="0"><root><mxCell id="0"/><mxCell id="1" parent="0"/>${cells.join('')}</root></mxGraphModel></diagram>`;
}

// ---------- 节点（全部核对自真实源码，2026-12-15） ----------
const GRAY = '#EFEFEF';
const nodes = [
  { id: 'authCtrl', name: 'AuthController', stereo: '«@RestController · /api/auth»', x: 60, y: 100, minW: 340,
    fields: ['-authService: AuthService'],
    methods: ['+register(RegisterRequest): ApiResponse<UserView>', '+login(LoginRequest): ApiResponse<LoginResponse>'] },
  { id: 'regReq', name: 'RegisterRequest', stereo: '«record»', x: 60, y: 380, noMethods: true,
    fields: ['username: String', 'password: String', 'phone: String', 'email: String'] },
  { id: 'loginReq', name: 'LoginRequest', stereo: '«record»', x: 60, y: 560, noMethods: true,
    fields: ['username: String', 'password: String'] },
  { id: 'apiResp', name: 'ApiResponse<T>', stereo: '«record»', x: 60, y: 720, minW: 300,
    fields: ['code: int', 'message: String', 'data: T'],
    methods: ['§+ok(T): ApiResponse<T>', '§+ok(): ApiResponse<Void>', '§+error(int, String): ApiResponse<T>'] },
  { id: 'authSvc', name: 'AuthService', stereo: '«@Service»', x: 620, y: 100, minW: 340,
    fields: ['-userMapper: SysUserMapper', '-passwordEncoder: PasswordEncoder', '-jwtUtil: JwtUtil'],
    methods: ['+register(RegisterRequest): UserView', '+login(LoginRequest): LoginResponse', '+me(Long): UserView', '-assertUnique(String, SFunction, String): void', '-blankToNull(String): String'] },
  { id: 'userMapper', name: 'SysUserMapper', stereo: '«interface · @MapperScan 扫描»', x: 620, y: 440, minW: 300,
    methods: ['…（空接口，CRUD 全部继承 BaseMapper）'] },
  { id: 'baseMapper', name: 'BaseMapper<T>', stereo: '«interface · MyBatis-Plus»', x: 620, y: 620, minW: 320, fill: GRAY,
    methods: ['+selectById(Serializable): T', '+insert(T): int', '+updateById(T): int', '+selectOne(Wrapper<T>): T', '+selectCount(Wrapper<T>): Long', '…（其余 CRUD 略）'] },
  { id: 'sysUser', name: 'SysUser', stereo: '«entity · @TableName("sys_user")»', x: 620, y: 900, minW: 300,
    fields: ['-userId: Long  «@TableId AUTO»', '-username: String', '-passwordHash: String', '-phone: String', '-email: String', '-roleCode: String', '-accountStatus: Integer', '-lastLoginAt: LocalDateTime', '-createdAt: LocalDateTime', '-updatedAt: LocalDateTime'],
    methods: ['…（Lombok @Data 生成 getter/setter）'] },
  { id: 'jwtUtil', name: 'JwtUtil', stereo: '«@Component»', x: 1240, y: 100, minW: 320,
    fields: ['-key: SecretKey', '-expireSeconds: long'],
    methods: ['+generate(Long, String, String): String', '+parse(String): AuthUser', '+expireSeconds(): long', '+key(): SecretKey'] },
  { id: 'authUser', name: 'AuthUser', stereo: '«record»', x: 1240, y: 380, noMethods: true,
    fields: ['userId: Long', 'username: String', 'roleCode: String'] },
  { id: 'pwdEnc', name: 'PasswordEncoder', stereo: '«interface · Spring Security»', x: 1240, y: 560, minW: 320, fill: GRAY,
    methods: ['+encode(CharSequence): String', '+matches(CharSequence, String): boolean'] },
  { id: 'userView', name: 'UserView', stereo: '«record»', x: 1240, y: 740, minW: 300,
    fields: ['userId: Long', 'username: String', 'phone: String', 'email: String', 'roleCode: String', 'accountStatus: Integer', 'lastLoginAt: LocalDateTime'],
    methods: ['§+from(SysUser): UserView'] },
  { id: 'loginResp', name: 'LoginResponse', stereo: '«record»', x: 1240, y: 1040, minW: 320,
    fields: ['token: String', 'expiresIn: long', 'user: UserView'],
    methods: ['§+of(String, long, SysUser): LoginResponse'] },
];

// ---------- 关系（对应真实代码语义） ----------
const edges = [
  { from: 'authCtrl', to: 'authSvc', type: 'assoc', label: '构造注入 1', exit: [1, 0.5], entry: [0, 0.5] },
  { from: 'authCtrl', to: 'regReq', type: 'dep', label: '«use»', exit: [0.5, 1], entry: [0.5, 0] },
  { from: 'authCtrl', to: 'loginReq', type: 'dep', label: '«use»', exit: [0, 0.7], entry: [0, 0.5], points: [[35, 205], [35, 610]] },
  { from: 'authCtrl', to: 'apiResp', type: 'dep', label: '«use» 包装返回', exit: [0, 0.9], entry: [0, 0.5], points: [[15, 235], [15, 805]] },
  { from: 'authSvc', to: 'userMapper', type: 'assoc', label: '构造注入 1', exit: [0.5, 1], entry: [0.5, 0] },
  { from: 'authSvc', to: 'jwtUtil', type: 'assoc', label: '构造注入 1', exit: [1, 0.2], entry: [0, 0.5] },
  { from: 'authSvc', to: 'pwdEnc', type: 'assoc', label: '构造注入 1', exit: [1, 0.6], entry: [0, 0.5], points: [[1180, 238], [1180, 615]] },
  { from: 'authSvc', to: 'userView', type: 'dep', label: '«create»', exit: [1, 0.8], entry: [0, 0.3], points: [[1080, 284], [1080, 810]] },
  { from: 'authSvc', to: 'loginResp', type: 'dep', label: '«create»', exit: [1, 0.95], entry: [0, 0.3], points: [[1120, 318], [1120, 1082]] },
  { from: 'authSvc', to: 'sysUser', type: 'dep', label: '«use» 实体读写', exit: [0, 0.8], entry: [0, 0.3], points: [[540, 284], [540, 984]] },
  { from: 'userMapper', to: 'baseMapper', type: 'gen', label: 'extends', exit: [0.5, 1], entry: [0.5, 0] },
  { from: 'userMapper', to: 'sysUser', type: 'dep', label: '«bind» T=SysUser', exit: [1, 0.5], entry: [1, 0.25], points: [[1000, 485], [1000, 970]] },
  { from: 'jwtUtil', to: 'authUser', type: 'dep', label: '«create» parse()', exit: [0.5, 1], entry: [0.5, 0] },
  { from: 'loginResp', to: 'userView', type: 'assoc', label: 'user 1', exit: [0.5, 0], entry: [0.5, 1] },
  { from: 'userView', to: 'sysUser', type: 'dep', label: '«use» from()', exit: [0, 0.7], entry: [1, 0.6], points: [[1160, 901], [1160, 1068]] },
];

const LEGEND = '实线开箭头=关联（构造注入 / record 组件，端点 1 为多重性）；虚线开箭头=依赖（«use» 使用 / «create» 创建 / «bind» 泛型绑定）；实线空心三角=泛化（接口继承）；灰底=外部框架类型；下划线=静态方法；…=节选省略';
const notes = [{ x: 60, y: 1040, w: 500, h: 130, text: '说明：SysUserMapper 为空接口，selectById / insert / updateById / selectOne / selectCount 等 CRUD 全部继承自 BaseMapper<SysUser>；PasswordEncoder 由 SecurityConfig 以 @Bean 装配 BCryptPasswordEncoder 实现；SysUser 的 getter/setter 由 Lombok @Data 生成（图中省略）。所有签名核对自 2026-12-15 源码。' }];

const page = pageXml('UML-登录认证链路', '药安鉴 UML 类图 · 登录认证链路（com.hnucm.allergy.user / security / mapper / common）', LEGEND, nodes, edges, notes);
const xml = `<mxfile host="app.diagrams.net" type="device">${page}</mxfile>`;
fs.writeFileSync(path.join(root, 'docs/design/UML_CLASS_AUTH.drawio'), xml, 'utf8');
console.log('已生成 docs/design/UML_CLASS_AUTH.drawio（单页）');
