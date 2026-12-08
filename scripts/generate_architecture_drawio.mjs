// 生成系统级架构图 docs/design/ARCHITECTURE.drawio（两页，自包含，无外部输入）。
// 页1 系统总览：浏览器 → 宿主机 Nginx → 容器 nginx → backend → mysql + 外部四服务降级 + 开发环境对照。
// 页2 后端模块：20 包实测 import 依赖（0.10.11）+ AI 子系统边界（screening 不依赖 AI 包）。
// 事实来源：deploy/docker-compose.prod.yml、application.yml、包 import 扫描、SRS.md。
// 用法：node scripts/generate_architecture_drawio.mjs
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const esc = (s) => String(s ?? '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
const ROOT = '<mxCell id="0"/><mxCell id="1" parent="0"/>';

function box(id, value, x, y, w, h, { parent = '1', style = 'rounded=0;whiteSpace=wrap;html=1;fontSize=12;' } = {}) {
  return `<mxCell id="${esc(id)}" value="${esc(value)}" style="${esc(style)}" vertex="1" parent="${esc(parent)}"><mxGeometry x="${x}" y="${y}" width="${w}" height="${h}" as="geometry"/></mxCell>`;
}
function edge(id, source, target, { value = '', style = 'endArrow=block;html=1;rounded=0;fontSize=10;', parent = '1', points = null, exit = null, entry = null } = {}) {
  const v = value ? ` value="${esc(value)}"` : '';
  let st = style;
  if (exit) st += `exitX=${exit[0]};exitY=${exit[1]};exitDx=0;exitDy=0;`;
  if (entry) st += `entryX=${entry[0]};entryY=${entry[1]};entryDx=0;entryDy=0;`;
  const pts = points ? `<Array as="points">${points.map(([x, y]) => `<mxPoint x="${x}" y="${y}"/>`).join('')}</Array>` : '';
  return `<mxCell id="${esc(id)}"${v} style="${esc(st)}" edge="1" parent="${esc(parent)}" source="${esc(source)}" target="${esc(target)}"><mxGeometry relative="1" as="geometry">${pts}</mxGeometry></mxCell>`;
}
function diagramXml(name, cells) {
  return `<diagram id="${esc(name)}" name="${esc(name)}"><mxGraphModel dx="1400" dy="900" grid="0" gridSize="10" guides="1" tooltips="1" connect="1" arrows="1" fold="1" page="0" pageScale="1" pageWidth="1654" pageHeight="2336" math="0" shadow="0"><root>${ROOT}${cells.join('')}</root></mxGraphModel></diagram>`;
}
const groupStyle = 'rounded=0;whiteSpace=wrap;html=1;dashed=1;verticalAlign=top;fontStyle=1;fontSize=13;fillColor=none;';
const noteStyle = 'rounded=0;whiteSpace=wrap;html=1;align=left;spacing=8;fontSize=11;fillColor=none;';
const dashedEdge = 'endArrow=block;html=1;rounded=0;dashed=1;fontSize=10;';
const ortho = 'endArrow=block;html=1;rounded=0;edgeStyle=orthogonalEdgeStyle;fontSize=10;';

// ---------- 页1 系统总览 ----------
const p1 = [];
p1.push(box('browser', '用户浏览器\nVue 3.5 SPA（10 用户视图 + 7 管理页面）\naxios 注入 JWT / fetch 读 SSE', 60, 40, 340, 90));
p1.push(box('hostngx', '宿主机 Nginx\nHTTPS 443（自签名 IP 证书，无域名，BUG-026）\n/yaoanjian/ 反代 127.0.0.1:8090', 60, 190, 340, 80));
p1.push(box('ngx', '容器 nginx（frontend 镜像）\n静态资源 + /api 反向代理\nSSE 关闭代理缓冲', 60, 330, 340, 80));
p1.push(box('be', '容器 backend · Spring Boot 3.2.5 / Java 17（8080）', 60, 470, 620, 400, { style: groupStyle }));
p1.push(box('ctl', 'Controller 层\n27 个 REST 控制器\n统一 ApiResponse', 30, 50, 170, 80, { parent: 'be' }));
p1.push(box('svc', 'Service 层\n32 个服务\n归属 / 授权校验', 30, 170, 170, 80, { parent: 'be' }));
p1.push(box('mp', 'Mapper 层\nMyBatis-Plus 3.5.7', 30, 290, 170, 70, { parent: 'be' }));
p1.push(box('ag', 'Agent 编排\n白名单工具 ≤5 次\n8s 超时 + 一次重试', 250, 50, 160, 80, { parent: 'be' }));
p1.push(box('rule', '规则引擎\n风险唯一权威\n仅 APPROVED 关联', 250, 170, 160, 80, { parent: 'be' }));
p1.push(box('rag', 'RAG 混合检索\nBM25 + bge-m3\nCRAG 外部增强', 250, 290, 160, 70, { parent: 'be' }));
p1.push(box('guard', '输入 / 输出守卫\n话题门禁\n风险一致性校验', 440, 50, 150, 80, { parent: 'be' }));
p1.push(box('audit', '审计与清理\n保留 90 天\n每日 03:30 清理', 440, 170, 150, 80, { parent: 'be' }));
p1.push(box('llmc', 'LLM 客户端\n15s 超时 / 重试 2\ntemp 0.3', 440, 290, 150, 70, { parent: 'be' }));
p1.push(edge('p1e1', 'browser', 'hostngx', { value: 'HTTPS' }));
p1.push(edge('p1e2', 'hostngx', 'ngx', { value: 'HTTP 8090' }));
p1.push(edge('p1e3', 'ngx', 'be', { value: '/api + SSE' }));
p1.push(box('db', '容器 mysql · MySQL 8.0.34\n37 表 · data 内部网络，不暴露公网\nmysql_data 卷持久化', 60, 940, 340, 90));
p1.push(edge('p1e4', 'be', 'db', { value: 'JDBC 3306' }));
p1.push(edge('p1e5', 'ctl', 'svc', { parent: 'be' }));
p1.push(edge('p1e6', 'svc', 'mp', { parent: 'be' }));
p1.push(edge('p1e7', 'ctl', 'ag', { parent: 'be' }));
p1.push(edge('p1e8', 'ag', 'rule', { parent: 'be', value: '只读评估' }));
// 内部边走竖直走廊，避免穿过规则引擎 / 审计箱体（x=285 与 x=485）
p1.push(edge('p1e9', 'ag', 'rag', { style: ortho, exit: [0, 0.75], entry: [0, 0.5], points: [[285, 580], [285, 795]] }));
p1.push(edge('p1e10', 'ag', 'llmc', { style: ortho, exit: [1, 0.75], entry: [0, 0.5], points: [[485, 580], [485, 795]] }));
p1.push(edge('p1e11', 'svc', 'rule', { parent: 'be' }));
p1.push(edge('p1e12', 'ag', 'guard', { parent: 'be' }));
p1.push(edge('p1e13', 'ag', 'audit', { parent: 'be', value: '工具留痕' }));
// 外部服务（右列）
p1.push(box('ds', 'DeepSeek API\ndeepseek-chat · SSE 流式\n15s 超时 / 重试 2 / 退避 500ms', 820, 470, 320, 80));
p1.push(box('sf', 'SiliconFlow\nBAAI/bge-m3 · 1024 维\n失效回退本地哈希（诚实标注非语义）', 820, 580, 320, 80));
p1.push(box('bing', 'Bing 网页抓取\nCRAG 基础源 · 6s 超时 / 最多 5 条', 820, 690, 320, 70));
p1.push(box('bocha', '博查搜索 API\nCRAG 降级源 · 配额 50/用户/日\n200/全局/日 · 间隔 ≥30s', 820, 790, 320, 80));
// 外部四边显式锚点+走廊：x=710/745/780 竖直走廊，组底 y=845/858 水平走廊，杜绝穿框与压边
p1.push(edge('p1e14', 'llmc', 'ds', { value: 'HTTPS', style: ortho, exit: [1, 0.5], entry: [0, 0.5], points: [[710, 795], [710, 510]] }));
p1.push(edge('p1e15', 'rag', 'sf', { value: 'Embedding', style: ortho, exit: [0.5, 1], entry: [0, 0.5], points: [[390, 845], [745, 845], [745, 620]] }));
p1.push(edge('p1e16', 'rag', 'bing', { value: '证据不足时', style: ortho, exit: [0.25, 1], entry: [0, 0.5], points: [[350, 858], [780, 858], [780, 725]] }));
p1.push(edge('p1e17', 'bing', 'bocha', { value: '失效切换', style: dashedEdge, exit: [0.5, 1], entry: [0.5, 0] }));
// 开发环境对照（右上）
p1.push(box('dev', '开发环境（无 Docker）', 820, 40, 560, 250, { style: groupStyle }));
p1.push(box('ide', 'IDE 后端 8080\n+ vite 5173\n共享 MySQL 3306', 30, 60, 240, 120, { parent: 'dev' }));
p1.push(box('ts', '隔离测试栈\n后端 8082 + vite 5174\nMySQL 3307（teststack.ps1）', 300, 60, 230, 120, { parent: 'dev' }));
p1.push(box('compose', '生产编排 deploy/docker-compose.prod.yml：三容器 mysql / backend / nginx；edge + data（internal）双网络；healthcheck；restart unless-stopped；内存限制 512 / 768 / 64 MB；卷 mysql_data / app_logs / nginx_logs / rag_uploads。镜像版本由 APP_VERSION 控制（生产落后于开发基线 0.10.11，BUG-026 登记在案）。', 820, 320, 560, 110, { style: noteStyle }));
p1.push(box('src', '请求链路：浏览器 → 宿主机 Nginx（HTTPS）→ 容器 nginx → backend → mysql；外部依赖失效一律受控降级，不伪造结果。', 820, 940, 560, 60, { style: noteStyle }));

// ---------- 页2 后端模块依赖（20 包，import 实测） ----------
const p2 = [];
p2.push(box('gsec', '接入与安全', 40, 40, 780, 130, { style: groupStyle }));
p2.push(box('user', 'user\n注册 / 登录 / JWT 签发', 30, 50, 160, 60, { parent: 'gsec' }));
p2.push(box('security', 'security\nJwtAuthFilter / 角色规则', 230, 50, 160, 60, { parent: 'gsec' }));
p2.push(box('config', 'config\nCORS / 分页 / OpenAPI', 430, 50, 160, 60, { parent: 'gsec' }));
p2.push(box('common', 'common\nApiResponse / 异常', 620, 50, 130, 60, { parent: 'gsec' }));
p2.push(box('gbiz', '业务域', 40, 220, 1360, 130, { style: groupStyle }));
p2.push(box('profile', 'profile\n档案 / 过敏史 / 权限', 30, 50, 160, 60, { parent: 'gbiz' }));
p2.push(box('family', 'family\n家属授权 VIEW/EDIT', 225, 50, 160, 60, { parent: 'gbiz' }));
p2.push(box('medication', 'medication\n用药 / 反应记录', 420, 50, 160, 60, { parent: 'gbiz' }));
p2.push(box('screening', 'screening\n规则引擎 / 筛查', 615, 50, 160, 60, { parent: 'gbiz' }));
p2.push(box('knowledge', 'knowledge\n药品查询 / 详情', 810, 50, 160, 60, { parent: 'gbiz' }));
p2.push(box('allergen', 'allergen\n过敏原字典', 1005, 50, 160, 60, { parent: 'gbiz' }));
p2.push(box('admin', 'admin\n知识治理 / 统计 / 用户', 1195, 50, 140, 60, { parent: 'gbiz' }));
p2.push(box('gai', 'AI 子系统（边界：screening / 规则引擎不依赖任何 AI 包，import 扫描实证）', 40, 420, 1030, 280, { style: groupStyle }));
p2.push(box('assistant', 'assistant\n兼容助手接口', 30, 50, 180, 60, { parent: 'gai' }));
p2.push(box('ai', 'ai\n结果页 AI 建议', 280, 50, 180, 60, { parent: 'gai' }));
p2.push(box('chat', 'chat\n/api/ai 兼容问答', 530, 50, 180, 60, { parent: 'gai' }));
p2.push(box('conversation', 'conversation\n历史会话', 780, 50, 180, 60, { parent: 'gai' }));
p2.push(box('agent', 'agent\nAgent 编排 / 审计', 30, 170, 180, 60, { parent: 'gai' }));
p2.push(box('llm', 'llm\nLLM 客户端', 280, 170, 180, 60, { parent: 'gai' }));
p2.push(box('ragp', 'rag\nRAG 检索 / 文档管理', 530, 170, 180, 60, { parent: 'gai' }));
p2.push(box('kg', 'kg\n知识图谱 / 批量导入', 780, 170, 180, 60, { parent: 'gai' }));
p2.push(box('mapper', 'mapper\nMyBatis-Plus Mapper 接口\n（实体类位于各业务包）', 40, 760, 300, 80));
p2.push(box('mysql', 'MySQL 8.0\n37 表', 420, 755, 200, 90, { style: 'shape=cylinder3;whiteSpace=wrap;html=1;boundedLbl=1;backgroundOutline=1;size=15;fontSize=12;' }));
p2.push(edge('p2db', 'mapper', 'mysql', { value: 'JDBC' }));
// 实测依赖边（省略 common / mapper 目标，见注记）
const deps = [
  ['security', 'user'], ['user', 'security'],
  ['family', 'profile'], ['family', 'user'],
  ['profile', 'screening'], ['profile', 'allergen'],
  ['screening', 'profile'], ['screening', 'knowledge'], ['screening', 'allergen'],
  ['medication', 'profile'],
  ['admin', 'knowledge'], ['admin', 'profile'], ['admin', 'screening'], ['admin', 'medication'], ['admin', 'allergen'], ['admin', 'user'],
  ['kg', 'admin'], ['kg', 'knowledge'], ['kg', 'allergen'],
  ['ragp', 'kg'], ['ragp', 'knowledge'], ['ragp', 'allergen'],
  ['assistant', 'knowledge'], ['assistant', 'profile'], ['assistant', 'screening'], ['assistant', 'allergen'],
  ['ai', 'screening'],
  ['chat', 'conversation'], ['chat', 'llm'], ['chat', 'ragp'], ['chat', 'screening'],
  ['conversation', 'llm'],
  ['agent', 'chat'], ['agent', 'conversation'], ['agent', 'kg'], ['agent', 'llm'], ['agent', 'medication'], ['agent', 'profile'], ['agent', 'ragp'], ['agent', 'screening'], ['agent', 'user'],
];
deps.forEach(([s, t], i) => p2.push(edge('p2d' + i, s, t, { style: ortho })));
p2.push(box('p2note', '注：依赖边为 0.10.11 源码 import 扫描实测；所有包均依赖 common（响应/异常）与 mapper（数据访问），图中省略这两类边。profile 与 screening、user 与 security 存在包级双向引用（实体/工具类共享）。AI 包对业务服务只读复用；Agent 工具层重新校验权限，身份仅取认证上下文。', 40, 880, 1360, 70, { style: noteStyle }));

const xml = `<mxfile host="app.diagrams.net" type="device">${diagramXml('第1页-系统总览', p1)}${diagramXml('第2页-后端模块依赖', p2)}</mxfile>`;
fs.writeFileSync(path.join(root, 'docs/design/ARCHITECTURE.drawio'), xml, 'utf8');
console.log(`OK: 2 页；页1 ${p1.length} cells；页2 ${p2.length} cells（依赖边 ${deps.length}）`);
