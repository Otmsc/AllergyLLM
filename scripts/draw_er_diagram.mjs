// DEC-046: Generate Chen-notation ER diagram (3 pages) mimicking the hand-drawn
// reference style from C:/Users/tom/Documents/未命名绘图 (1).drawio.
// Entities = 120x60 rectangles, relationships = 80x80 rhombus, plain straight
// edges with per-edge 1/N cardinality labels. Output: docs/design/ER_DIAGRAM.drawio
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const OUT = path.join(ROOT, 'docs', 'design', 'ER_DIAGRAM.drawio');

const S_ENTITY = 'rounded=0;whiteSpace=wrap;html=1;';
const S_REL = 'rhombus;whiteSpace=wrap;html=1;shapeInside=1;';
const S_EDGE = 'endArrow=none;html=1;rounded=0;defaultLabelBackgroundColor=page;labelPadding=0 4;';
const S_LABEL = 'edgeLabel;html=1;align=center;verticalAlign=middle;resizable=0;points=[];inheritText=1;defaultLabelBackgroundColor=page;labelPadding=0 4;';
const S_TEXT = 'text;html=1;align=left;verticalAlign=top;whiteSpace=wrap;';

const esc = (s) => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');

class Page {
  constructor(name) { this.name = name; this.cells = []; this.nodes = {}; this.n = 0; }
  id() { return `n${++this.n}`; }
  entity(key, label, x, y) {
    const id = this.id();
    this.nodes[key] = { id, kind: 'entity', x, y, w: 120, h: 60 };
    this.cells.push(`<mxCell id="${id}" parent="1" style="${S_ENTITY}" value="${esc(label)}" vertex="1"><mxGeometry x="${x}" y="${y}" width="120" height="60" as="geometry"/></mxCell>`);
  }
  rel(key, label, x, y) {
    const id = this.id();
    this.nodes[key] = { id, kind: 'rel', x, y, w: 80, h: 80 };
    this.cells.push(`<mxCell id="${id}" parent="1" style="${S_REL}" value="${esc(label)}" vertex="1"><mxGeometry x="${x}" y="${y}" width="80" height="80" as="geometry"/></mxCell>`);
  }
  text(label, x, y, w, h, size, bold) {
    const id = this.id();
    const style = S_TEXT + `fontSize=${size};` + (bold ? 'fontStyle=1;' : '');
    this.cells.push(`<mxCell id="${id}" parent="1" style="${style}" value="${esc(label)}" vertex="1"><mxGeometry x="${x}" y="${y}" width="${w}" height="${h}" as="geometry"/></mxCell>`);
  }
  // card: cardinality shown next to the entity end of this edge segment
  link(aKey, bKey, card, exit, entry) {
    const a = this.nodes[aKey], b = this.nodes[bKey];
    if (!a || !b) throw new Error(`missing node ${aKey} / ${bKey}`);
    const ax = a.x + exit[0] * a.w, ay = a.y + exit[1] * a.h;
    const bx = b.x + entry[0] * b.w, by = b.y + entry[1] * b.h;
    const eid = this.id(), lid = this.id();
    const style = `${S_EDGE}exitX=${exit[0]};exitY=${exit[1]};exitDx=0;exitDy=0;entryX=${entry[0]};entryY=${entry[1]};entryDx=0;entryDy=0;`;
    this.cells.push(`<mxCell id="${eid}" parent="1" source="${a.id}" target="${b.id}" style="${style}" edge="1"><mxGeometry relative="1" as="geometry"/></mxCell>`);
    const nearSource = a.kind === 'entity';
    const relX = nearSource ? -0.5 : 0.5;
    const horizontal = Math.abs(bx - ax) >= Math.abs(by - ay);
    const ox = horizontal ? 0 : 12, oy = horizontal ? -10 : 0;
    this.cells.push(`<mxCell id="${lid}" parent="${eid}" style="${S_LABEL}" value="${esc(card)}" connectable="0" vertex="1"><mxGeometry relative="1" x="${relX}" as="geometry"><mxPoint x="${ox}" y="${oy}" as="offset"/></mxGeometry></mxCell>`);
  }
  xml() {
    return `<diagram name="${esc(this.name)}" id="er-${this.n}"><mxGraphModel dx="1600" dy="1200" grid="1" gridSize="10" guides="1" tooltips="1" connect="1" arrows="1" fold="1" page="1" pageScale="1" pageWidth="1760" pageHeight="1400" math="0" shadow="0"><root><mxCell id="0"/><mxCell id="1" parent="0"/>${this.cells.join('')}</root></mxGraphModel></diagram>`;
  }
}

const H = [[1, 0.5], [0, 0.5]];   // horizontal left->right
const HL = [[0, 0.5], [1, 0.5]];  // horizontal right->left
const V = [[0.5, 1], [0.5, 0]];   // vertical top->bottom
const VU = [[0.5, 0], [0.5, 1]];  // vertical bottom->top

// ---------------- Page 1: core business ----------------
const p1 = new Page('第1页-核心业务');
p1.text('药物过敏智能筛查平台 ER 图（一）：核心业务', 40, 20, 900, 30, 16, true);
p1.entity('user', '用户账户表', 40, 100);
p1.entity('profile', '用户健康档案表', 420, 100);
p1.entity('pa', '个人过敏档案明细表', 800, 100);
p1.entity('allergen', '过敏原信息表', 1180, 100);
p1.entity('access', '档案共享授权表', 40, 420);
p1.entity('screen', '药物过敏筛查记录表', 420, 420);
p1.entity('adverse', '用药不良反应记录表', 800, 420);
p1.entity('med', '个人用药记录表', 1180, 420);
p1.entity('advice', 'AI辅助建议记录表', 40, 740);
p1.entity('detail', '筛查成分匹配明细表', 420, 740);
p1.entity('drug', '药品信息表', 1180, 740);
p1.entity('di', '药品成分信息表', 800, 1060);
p1.rel('r_create', '创建/拥有', 240, 90);
p1.rel('r_pa', '过敏档案', 620, 90);
p1.rel('r_allergen', '过敏原', 1000, 90);
p1.rel('r_screen', '发起筛查', 440, 240);
p1.rel('r_med', '用药记录', 820, 250);
p1.rel('r_share', '共享授权', 240, 250);
p1.rel('r_granted', '被授权人', 60, 250);
p1.rel('r_react', '反应记录', 1000, 410);
p1.rel('r_corr', '对应药品', 1200, 560);
p1.rel('r_sdrug', '筛查药品可为空', 820, 560);
p1.rel('r_detail', '筛查明细', 440, 560);
p1.rel('r_advice', '生成辅助建议', 240, 560);
p1.rel('r_target', '匹配目标可为空', 640, 880);
p1.rel('r_comp', '组成', 1000, 880);
p1.link('user', 'r_create', '1', ...H); p1.link('r_create', 'profile', 'N', ...H);
p1.link('profile', 'r_pa', '1', ...H); p1.link('r_pa', 'pa', 'N', ...H);
p1.link('pa', 'r_allergen', 'N', ...H); p1.link('r_allergen', 'allergen', '1', ...H);
p1.link('profile', 'r_screen', '1', ...V); p1.link('r_screen', 'screen', 'N', ...V);
p1.link('profile', 'r_med', '1', [1, 1], [0, 0.5]); p1.link('r_med', 'med', 'N', [1, 0.5], [0.5, 0]);
p1.link('med', 'r_react', '1', ...HL); p1.link('r_react', 'adverse', 'N', ...HL);
p1.link('med', 'r_corr', 'N', ...V); p1.link('r_corr', 'drug', '1', ...V);
p1.link('screen', 'r_sdrug', 'N', [1, 1], [0, 0.5]); p1.link('r_sdrug', 'drug', '1', [1, 0.5], [0, 0.5]);
p1.link('screen', 'r_detail', '1', ...V); p1.link('r_detail', 'detail', 'N', ...V);
p1.link('detail', 'r_target', 'N', [1, 1], [0, 0.5]); p1.link('r_target', 'di', '1', [1, 0.5], [0.5, 0]);
p1.link('drug', 'r_comp', '1', [0, 1], [1, 0.5]); p1.link('r_comp', 'di', 'N', [0, 0.5], [1, 0.5]);
p1.link('screen', 'r_advice', '1', [0, 1], [0.5, 0]); p1.link('r_advice', 'advice', 'N', ...V);
p1.link('profile', 'r_share', '1', [0, 1], [0.5, 0]); p1.link('r_share', 'access', 'N', ...V);
p1.link('access', 'r_granted', 'N', ...VU); p1.link('r_granted', 'user', '1', ...VU);
p1.text('图例：矩形=实体（中文表名）；菱形=联系；1/N=基数；“可为空”表示外键允许为空。', 40, 1170, 1300, 24, 12, false);
p1.text('省略的逻辑关联：screening_record.operator_user_id、medication_record.created_by、profile_access.granted_by_user_id 指向用户账户表；adverse_reaction.profile_id 指向用户健康档案表；screening_detail 另引用 ingredient、allergen、profile_allergy、ingredient_allergen、knowledge_source（见第2页）。', 40, 1200, 1660, 44, 11, false);
p1.text('表名对照：用户账户表=sys_user；用户健康档案表=user_profile；个人过敏档案明细表=profile_allergy；过敏原信息表=allergen；档案共享授权表=profile_access；药物过敏筛查记录表=screening_record；用药不良反应记录表=adverse_reaction；个人用药记录表=medication_record；AI辅助建议记录表=ai_advice_record；筛查成分匹配明细表=screening_detail；药品信息表=drug；药品成分信息表=drug_ingredient。', 40, 1250, 1660, 60, 11, false);

// ---------------- Page 2: knowledge graph ----------------
const p2 = new Page('第2页-知识图谱');
p2.text('药物过敏智能筛查平台 ER 图（二）：药品-成分-过敏原知识图谱', 40, 20, 1100, 30, 16, true);
p2.entity('drug_alias', '药品别名表', 40, 100);
p2.entity('ing_alias', '成分别名表', 800, 100);
p2.entity('alg_alias', '过敏原别名表', 1560, 100);
p2.entity('drug', '药品信息表', 40, 420);
p2.entity('di', '药品成分信息表', 420, 420);
p2.entity('ing', '成分信息表', 800, 420);
p2.entity('ia', '成分过敏原关联表', 1180, 420);
p2.entity('allergen', '过敏原信息表', 1560, 420);
p2.entity('instr', '药品说明书表', 40, 740);
p2.entity('ing_src', '成分来源表', 420, 740);
p2.entity('ing_cat', '成分分类关联表', 800, 740);
p2.entity('drug_cat', '药品分类字典表', 1180, 740);
p2.entity('alg_react', '过敏原典型反应表', 1560, 740);
p2.entity('drug_src', '药品来源表', 420, 1060);
p2.entity('ks', '知识来源表', 800, 1060);
p2.entity('kr', '过敏反应字典表', 1560, 1060);
p2.rel('r_da', '别名', 60, 240);
p2.rel('r_ia', '别名', 820, 240);
p2.rel('r_aa', '别名', 1580, 240);
p2.rel('r_comp', '组成', 240, 410);
p2.rel('r_ing', '成分', 620, 410);
p2.rel('r_allergy', '过敏关联', 1000, 410);
p2.rel('r_alg', '过敏原', 1380, 410);
p2.rel('r_instr', '说明书', 60, 560);
p2.rel('r_isrc', '来源成分', 620, 560);
p2.rel('r_class', '归类', 820, 560);
p2.rel('r_typical', '典型反应', 1580, 560);
p2.rel('r_cat', '分类', 1000, 730);
p2.rel('r_dsrc', '来源药品', 240, 880);
p2.rel('r_is2', '来源', 620, 880);
p2.rel('r_react', '反应', 1580, 880);
p2.rel('r_ds2', '来源', 620, 1050);
p2.link('drug', 'r_comp', '1', ...H); p2.link('r_comp', 'di', 'N', ...H);
p2.link('di', 'r_ing', 'N', ...H); p2.link('r_ing', 'ing', '1', ...H);
p2.link('ing', 'r_allergy', '1', ...H); p2.link('r_allergy', 'ia', 'N', ...H);
p2.link('ia', 'r_alg', 'N', ...H); p2.link('r_alg', 'allergen', '1', ...H);
p2.link('drug', 'r_da', '1', ...VU); p2.link('r_da', 'drug_alias', 'N', ...VU);
p2.link('ing', 'r_ia', '1', ...VU); p2.link('r_ia', 'ing_alias', 'N', ...VU);
p2.link('allergen', 'r_aa', '1', ...VU); p2.link('r_aa', 'alg_alias', 'N', ...VU);
p2.link('drug', 'r_instr', '1', ...V); p2.link('r_instr', 'instr', 'N', ...V);
p2.link('drug', 'r_dsrc', '1', [1, 1], [0.5, 0]); p2.link('r_dsrc', 'drug_src', 'N', ...V);
p2.link('ing', 'r_isrc', '1', [0, 1], [1, 0.5]); p2.link('r_isrc', 'ing_src', 'N', [0, 0.5], [0.5, 0]);
p2.link('ing', 'r_class', '1', ...V); p2.link('r_class', 'ing_cat', 'N', ...V);
p2.link('ing_cat', 'r_cat', 'N', ...H); p2.link('r_cat', 'drug_cat', '1', ...H);
p2.link('allergen', 'r_typical', '1', ...V); p2.link('r_typical', 'alg_react', 'N', ...V);
p2.link('alg_react', 'r_react', 'N', ...V); p2.link('r_react', 'kr', '1', ...V);
p2.link('drug_src', 'r_ds2', 'N', ...H); p2.link('r_ds2', 'ks', '1', ...H);
p2.link('ing_src', 'r_is2', 'N', [1, 1], [0.5, 0]); p2.link('r_is2', 'ks', '1', [1, 0.5], [0.5, 0]);
p2.text('图例：矩形=实体（中文表名）；菱形=联系；1/N=基数。关联表（drug_ingredient、ingredient_allergen 等）按 Chen 记法画为实体，两侧各一个 1:N 联系。', 40, 1170, 1660, 24, 12, false);
p2.text('省略的来源关联：drug_instruction、drug_alias、ingredient_allergen、allergen_reaction 的 source_id 均指向知识来源表；ingredient_allergen.reviewed_by、drug_source.verified_by、ingredient_source.verified_by 指向用户账户表（见第1/3页）。drug_category 为共享分类字典，仅被 ingredient_category 引用，drug 表本身无分类列。', 40, 1200, 1660, 44, 11, false);
p2.text('表名对照：药品别名表=drug_alias；成分别名表=ingredient_alias；过敏原别名表=allergen_alias；药品信息表=drug；药品成分信息表=drug_ingredient；成分信息表=ingredient；成分过敏原关联表=ingredient_allergen；过敏原信息表=allergen；药品说明书表=drug_instruction；成分来源表=ingredient_source；成分分类关联表=ingredient_category；药品分类字典表=drug_category；过敏原典型反应表=allergen_reaction；药品来源表=drug_source；知识来源表=knowledge_source；过敏反应字典表=knowledge_reaction。', 40, 1250, 1660, 60, 11, false);

// ---------------- Page 3: AI assistant & RAG ----------------
const p3 = new Page('第3页-AI助手与RAG');
p3.text('药物过敏智能筛查平台 ER 图（三）：AI 助手、RAG 与知识治理', 40, 20, 1100, 30, 16, true);
p3.entity('user', '用户账户表', 40, 100);
p3.entity('conv', 'AI会话表', 420, 100);
p3.entity('msg', 'AI会话消息表', 800, 100);
p3.entity('pending', 'Agent待确认写入表', 40, 420);
p3.entity('quota', 'AI外部搜索配额表', 420, 420);
p3.entity('toollog', 'AI工具调用日志表', 800, 420);
p3.entity('drug', '药品信息表', 40, 600);
p3.entity('doc', 'RAG知识文档表', 420, 600);
p3.entity('chunk', 'RAG知识分段表', 800, 600);
p3.entity('batch', '知识导入批次表', 1180, 600);
p3.entity('err', '知识导入错误表', 1560, 600);
p3.entity('ksv', '知识图谱迁移版本表', 40, 920);
p3.entity('ks', '知识来源表', 420, 920);
p3.entity('rsv', 'RAG迁移版本表', 800, 920);
p3.entity('audit', '知识审核日志表', 1180, 920);
p3.rel('r_conv', '发起会话', 240, 90);
p3.rel('r_msg', '消息', 620, 90);
p3.rel('r_pending', '待确认写入', 60, 240);
p3.rel('r_quota', '搜索配额', 240, 250);
p3.rel('r_tool', '调用留痕', 640, 250);
p3.rel('r_appdrug', '适用药品可为空', 240, 590);
p3.rel('r_chunk', '分段', 620, 590);
p3.rel('r_src', '来源', 440, 740);
p3.rel('r_err', '错误明细', 1380, 590);
p3.link('user', 'r_conv', '1', ...H); p3.link('r_conv', 'conv', 'N', ...H);
p3.link('conv', 'r_msg', '1', ...H); p3.link('r_msg', 'msg', 'N', ...H);
p3.link('user', 'r_pending', '1', ...V); p3.link('r_pending', 'pending', 'N', ...V);
p3.link('user', 'r_quota', '1', [1, 1], [0, 0.5]); p3.link('r_quota', 'quota', 'N', ...V);
p3.link('conv', 'r_tool', '1', [1, 1], [0.5, 0]); p3.link('r_tool', 'toollog', 'N', ...V);
p3.link('drug', 'r_appdrug', '1', ...H); p3.link('r_appdrug', 'doc', 'N', ...H);
p3.link('doc', 'r_chunk', '1', ...H); p3.link('r_chunk', 'chunk', 'N', ...H);
p3.link('doc', 'r_src', 'N', ...V); p3.link('r_src', 'ks', '1', ...V);
p3.link('batch', 'r_err', '1', ...H); p3.link('r_err', 'err', 'N', ...H);
p3.text('图例：矩形=实体（中文表名）；菱形=联系；1/N=基数。知识图谱迁移版本表与RAG迁移版本表为 Flyway 迁移元数据，无外键，独立绘制。', 40, 1030, 1660, 24, 12, false);
p3.text('省略的逻辑关联：ai_rag_document.previous_document_id 自引用形成版本链；ai_rag_document.reviewed_by/created_by、ai_tool_call_log.user_id、agent_pending_write.conversation_id（逻辑）、knowledge_import_batch.created_by、knowledge_audit_log.operator_user_id 指向用户账户表或AI会话表；knowledge_audit_log.entity_id 多态指向各知识表，均省略连线。', 40, 1060, 1660, 44, 11, false);
p3.text('表名对照：用户账户表=sys_user；AI会话表=ai_conversation；AI会话消息表=ai_conversation_message；Agent待确认写入表=agent_pending_write；AI外部搜索配额表=ai_web_search_usage；AI工具调用日志表=ai_tool_call_log；药品信息表=drug；RAG知识文档表=ai_rag_document；RAG知识分段表=ai_rag_chunk；知识导入批次表=knowledge_import_batch；知识导入错误表=knowledge_import_error；知识图谱迁移版本表=knowledge_schema_version；知识来源表=knowledge_source；RAG迁移版本表=rag_schema_version；知识审核日志表=knowledge_audit_log。', 40, 1110, 1660, 60, 11, false);

const xml = `<mxfile host="app.diagrams.net">${p1.xml()}${p2.xml()}${p3.xml()}</mxfile>`;
fs.writeFileSync(OUT, xml, 'utf8');
console.log('written', OUT, xml.length, 'chars');
