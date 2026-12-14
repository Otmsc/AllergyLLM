// 药安鉴 · 中文公开说明书补全
// 仅补充经公开页面逐项核对过的字段；只写空值，不覆盖 openFDA、图片或已有内容。
// 用法：node scripts/supplement_cn_labels.mjs
// 产物：scripts/_cn_label_supplement.sql（含字段级来源 URL）

import fs from 'node:fs'
import path from 'node:path'

const ROOT = process.cwd()
const OUT = path.join(ROOT, 'scripts', '_cn_label_supplement.sql')

const src = (publisher, url, fields, type = 'REGULATORY_LABEL') => ({ publisher, url, fields, type })
const rows = [
  {
    id: 109, name: '头孢拉定胶囊',
    usage: '口服。成人常用量：一次0.25～0.5g（1～2粒），每6小时一次，感染较严重者一次可增至1g（4粒），但一日总量不超过4g（16粒）。小儿常用量：按体重一日25～50mg/kg。',
    sources: [src('广东恒健制药有限公司', 'http://www.hengjian.cn/article-29-76.html', ['usage_dosage'])]
  },
  {
    id: 112, name: '罗红霉素胶囊',
    usage: '空腹口服，一般疗程为5～12日。成人：一次150mg，一日2次；也可一次300mg，一日1次。儿童：一次按体重2.5～5mg/kg，一日2次。',
    sources: [src('丁香园用药助手', 'http://drugs.dxy.cn/139/aspirin/find_drugs.htm?drugId=94744', ['usage_dosage'], 'PUBLIC_DATABASE')]
  },
  {
    id: 117, name: '诺氟沙星胶囊',
    usage: '口服。1.大肠埃希菌、肺炎克雷伯菌及奇异变形菌所致的急性单纯性下尿路感染：一次0.4g，一日2次，疗程3日。2.其他病原菌所致的单纯性尿路感染：剂量同上，疗程7～10日。3.复杂性尿路感染：剂量同上，疗程10～21日。4.单纯性淋球菌性尿道炎：单次0.8～1.2g。5.急性及慢性前列腺炎：一次0.4g，一日2次，疗程28日。6.肠道感染：一次0.3～0.4g，一日2次，疗程5～7日。7.伤寒沙门菌感染：一日0.8～1.2g，分2～3次服用，疗程14～21日。',
    indications: '适用于敏感菌所致的尿路感染、淋病、前列腺炎、肠道感染和伤寒及其他沙门菌感染。由于使用氟喹诺酮类药物（包括诺氟沙星胶囊）已有报道发生严重不良反应，且对于一些患者，单纯性尿路感染有自限性，应在没有其他药物治疗时方可使用诺氟沙星胶囊。',
    storage: '遮光，密封保存。',
    sources: [src('苏州第三制药厂有限责任公司', 'http://suzhoudisanzhiyao.com/Home/kangganran/736.html', ['usage_dosage', 'indications', 'storage'])]
  },
  {
    id: 119, name: '克林霉素胶囊',
    usage: '成人，一次0.15～0.3g，一日4次口服，重症感染可增至一次0.45g，一日4次口服。4周或4周以上小儿，一日按体重8～16mg/kg，分3～4次口服。',
    sources: [src('苏州第三制药厂有限责任公司', 'http://suzhoudisanzhiyao.com/Home/kangganran/738.html', ['usage_dosage'])]
  },
  {
    id: 132, name: '尼美舒利颗粒',
    usage: '口服，一次0.05～0.1g，每日二次，餐后服用。最大单次剂量不超过100mg，疗程不能超过15天。建议使用最小的有效剂量、最短的疗程，以减少药品不良反应的发生。',
    sources: [src('国家药品监督管理局', 'https://www.nmpa.gov.cn/xxgk/fgwj/gzwj/gzwjyp/20110515145101552.html', ['usage_dosage'], 'OFFICIAL_DATABASE')]
  },
  {
    id: 134, name: '去痛片', english: 'Compound Aminopyrine Phenacetin Tablets',
    usage: '需要时服用，一次1～2片，一日1～3次。',
    indications: '用于发热及轻、中度的疼痛。',
    sources: [
      src('南通精华制药股份有限公司', 'http://www.ntjhzy.com/upload/2018/11/%E4%BA%A7%E5%93%81%E7%9F%A5%E8%AF%86/%E8%A5%BF%E8%8D%AF/%E5%8E%BB%E7%97%9B%E7%89%87/%E8%AF%B4%E6%98%8E%E4%B9%A6/%E5%8E%BB%E7%97%9B%E7%89%87%E8%AF%B4%E6%98%8E%E4%B9%A6.pdf', ['english_name', 'usage_dosage']),
      src('远大医药（中国）有限公司', 'https://www.grandpharma.cn/product/%E5%8E%BB%E7%97%9B%E7%89%87/', ['usage_dosage', 'indications'])
    ]
  },
  {
    id: 141, name: '多潘立酮片',
    usage: '口服。成人一次1片，一日3次，饭前15～30分钟服用。',
    indications: '用于消化不良、腹胀、嗳气、恶心、呕吐、腹部胀痛。',
    sources: [src('西安杨森制药有限公司', 'https://www.xian-janssen.com.cn/sites/default/files/PDF/%E5%A4%9A%E6%BD%98%E7%AB%8B%E9%85%AE%E7%89%87OTC%E8%AF%B4%E6%98%8E%E4%B9%A6_1.pdf', ['usage_dosage', 'indications'])]
  },
  {
    id: 142, name: '枸橼酸莫沙必利片',
    usage: '口服，一次5mg（1片），一日3次，饭前服用。',
    sources: [src('江苏豪森药业集团有限公司', 'https://cn.hspharm.com/upload/file/2023/04/12/a00c0984268a4ddb988e90ff88def5ce.pdf', ['usage_dosage'])]
  },
  {
    id: 143, name: '铝碳酸镁咀嚼片',
    usage: '咀嚼后咽下。一次1～2片，一日3次。餐后1～2小时、睡前或胃部不适时服用。',
    indications: '1.慢性胃炎。2.与胃酸有关的胃部不适症状，如胃痛、胃灼热感（烧心）、酸性嗳气、饱胀等。',
    sources: [src('安徽安科恒益药业有限公司', 'http://www.alkpharm.com/wap_products_detail_cn/id/35.html', ['usage_dosage', 'indications'])]
  },
  {
    id: 144, name: '蒙脱石散',
    usage: '口服，成人每次1袋（3克），一日3次。儿童1岁以下每日1袋，分3次服；1～2岁每日1～2袋，分3次服；2岁以上每日2～3袋，分3次服，服用时将本品倒入半杯温开水（约50毫升）中混匀快速服完。治疗急性腹泻时首次剂量应加倍。',
    indications: '用于成人及儿童急、慢性腹泻。',
    sources: [src('株洲千金药业股份有限公司', 'https://www.qjyy.com/huayao/180.html', ['usage_dosage', 'indications'])]
  },
  {
    id: 147, name: '双歧杆菌三联活菌胶囊',
    english: 'Live Combined Bifidobacterium, Lactobacillus and Enterococcus Capsules, Oral',
    usage: '口服。一日2次，每次2～4粒，重症加倍，饭后半小时温水服用。儿童用药酌减，婴幼儿服用时可将胶囊内药粉用温开水或温牛奶冲服。',
    sources: [
      src('丁香园用药助手', 'https://drugs.dxy.cn/business/drug/89225.htm', ['english_name', 'usage_dosage'], 'PUBLIC_DATABASE'),
      src('国家药品监督管理局', 'https://www.nmpa.gov.cn/wwwroot/swsms/52.htm', ['usage_dosage'], 'OFFICIAL_DATABASE')
    ]
  },
  {
    id: 148, name: '复方甘草片', english: 'Compound Liquorice Tablets',
    usage: '口服或含化。成人一次3～4片，一日3次。',
    indications: '用于镇咳祛痰。',
    sources: [src('神威药业集团有限公司', 'https://www.shineway.com/upload/%E5%93%81%E7%89%8C%E4%BA%A7%E5%93%81/files/java.text.SimpleDateFormat@f9e3bac0/befa73dcc2e94ca7ba2a2c8a8d86f5bc.pdf', ['english_name', 'usage_dosage', 'indications'])]
  },
  {
    id: 149, name: '复方甘草口服溶液', english: 'Compound Glycyrrhiza Oral Solution',
    usage: '口服。一次5～10毫升，一日3次，服时振摇。',
    indications: '用于上呼吸道感染、支气管炎和感冒时所产生的咳嗽及咳痰不爽。',
    storage: '遮光，密封，在阴凉干燥处保存。',
    sources: [src('国家药品监督管理局', 'https://www.nmpa.gov.cn/directory/web/nmpa/xxgk/fgwj/gzwj/gzwjyp/20040525010101620.html', ['english_name', 'usage_dosage', 'indications', 'storage'], 'OFFICIAL_DATABASE')]
  },
  {
    id: 150, name: '急支糖浆',
    usage: '口服。成人一次20～30毫升，一日3～4次；儿童一岁以内一次5毫升，一岁至三岁一次7毫升，三岁至七岁一次10毫升，七岁以上一次15毫升，一日3～4次。',
    indications: '清热化痰，宣肺止咳。用于治疗感冒后咳嗽、支气管炎咳嗽。',
    sources: [src('清华大学医院', 'https://xyy.tsinghua.edu.cn/info/1056/4547.htm', ['usage_dosage', 'indications'], 'PUBLIC_DATABASE')]
  },
  {
    id: 151, name: '藿香正气水',
    usage: '口服。一次5～10毫升，一日2次，用时摇匀。',
    indications: '解表化湿，理气和中。用于外感风寒、内伤湿滞或夏伤暑湿所致的感冒，症见头痛昏重、胸膈痞闷、脘腹胀痛、呕吐泄泻；胃肠型感冒见上述证候者。',
    sources: [src('湖南汉森制药股份有限公司', 'https://www.hansenzy.com/2019/zuoji_1229/34.html', ['usage_dosage', 'indications'])]
  },
  {
    id: 152, name: '连花清瘟胶囊', english: 'Lianhua Qingwen Capsule',
    usage: '口服。一次4粒，一日3次。',
    indications: '清瘟解毒，宣肺泄热。用于治疗流行性感冒属热毒袭肺证，症见：发热，恶寒，肌肉酸痛，鼻塞流涕，咳嗽，头痛，咽干咽痛，舌偏红，苔黄或黄腻。在新型冠状病毒肺炎的常规治疗中，可用于轻型、普通型引起的发热、咳嗽、乏力。',
    sources: [
      src('以岭药业', 'https://en.yiling.com/pro/lianhua-qingwen-capsule/', ['english_name']),
      src('以岭药业', 'https://yiling.cn/pro/lianhua-qingwen-capsule/', ['usage_dosage', 'indications'])
    ]
  },
  {
    id: 174, name: '盐酸氨溴索口服溶液',
    usage: '口服。本品最好在进餐时间服用，成人及12岁以上的儿童：每次10毫升，一日2次。12岁以下的儿童：6-12岁儿童：每次5毫升，一日2-3次；2-6岁儿童：每次2.5毫升，一日3次；1-2岁儿童：每次2.5毫升，一日2次。',
    indications: '适用于痰液粘稠不易咳出者。',
    sources: [
      src('丁香园用药助手', 'https://m.dxy.com/medicine/2161', ['usage_dosage'], 'PUBLIC_DATABASE'),
      src('博禾医药', 'https://yao.bohe.cn/drug/22220553.html', ['indications'], 'PUBLIC_DATABASE')
    ]
  },
  {
    id: 176, name: '复方氨酚烷胺片', english: 'Compound Paracetamol and Amantadine Hydrochloride Tablets',
    usage: '口服。一次1片，一日2次。',
    sources: [src('国家药品监督管理局', 'https://www.nmpa.gov.cn/wwwroot/sms3/025.htm', ['english_name', 'usage_dosage'], 'OFFICIAL_DATABASE')]
  },
  {
    id: 177, name: '板蓝根颗粒',
    usage: '开水冲服。一次5～10克（含蔗糖），一日3～4次。',
    indications: '清热解毒，凉血利咽。用于肺胃热盛所致的咽喉肿痛、口咽干燥；急性扁桃体炎见上述证候者。',
    sources: [src('华润三九医药股份有限公司', 'https://www.999.com.cn/gmqr/2023-12-06/488839.html', ['usage_dosage', 'indications'])]
  },
  {
    id: 178, name: '小柴胡颗粒',
    usage: '开水冲服，一次10～20克，一日3次。',
    indications: '解表散热，疏肝和胃。用于寒热往来，胸胁苦满，心烦喜吐，口苦咽干。',
    sources: [src('国家药品监督管理局', 'https://www.nmpa.gov.cn/wwwroot/otc2zy/0138.htm', ['usage_dosage', 'indications'], 'OFFICIAL_DATABASE')]
  },
  {
    id: 179, name: '复方鲜竹沥液',
    usage: '口服。一次20毫升，一日2～3次。',
    indications: '清热化痰，止咳。用于痰热咳嗽，痰黄黏稠。',
    sources: [
      src('云南省药品监督管理局', 'https://mpa.yn.gov.cn/zfxxgk/fdzdgknr/gsgg/201802/P020251013451722553337.pdf', ['usage_dosage'], 'OFFICIAL_DATABASE'),
      src('浙江康恩贝制药股份有限公司', 'https://www.conbapharm.com/products/detail/592.html', ['indications'])
    ]
  },
  {
    id: 190, name: '谷维素片', english: 'Oryzanol Tablets',
    usage: '口服。一次10～30mg（1～3片），一日3次。',
    indications: '神经官能症、经前期紧张综合征、更年期综合征的镇静助眠。',
    sources: [
      src('药品说明书公开资料', 'https://www.yaopinnet.com/sms_pdf/H11020402t.pdf', ['english_name', 'usage_dosage'], 'PUBLIC_DATABASE'),
      src('天津太平洋制药有限公司', 'https://cn.tj-pacific.com/pharmaceuticals/tablets/oryzanol-tablets.html', ['usage_dosage', 'indications'])
    ]
  },
  {
    id: 191, name: '维生素B1片',
    usage: '口服，成人一次1片（10mg），一日3次。',
    indications: '用于预防和治疗维生素B1缺乏症，如脚气病、神经炎。',
    sources: [
      src('广东恒健制药有限公司', 'http://www.hengjian.cn/article-28-63.html', ['usage_dosage']),
      src('江西新赣江药业有限公司', 'http://www.xgjyy.com/Column35/67', ['usage_dosage', 'indications'])
    ]
  },
  {
    id: 192, name: '维生素C片',
    usage: '口服。用于补充维生素C：成人一日1片。用于治疗维生素C缺乏：成人一次1～2片，一日3次；儿童一日1～3片。至少服2周。',
    indications: '用于预防坏血病，也可用于各种急慢性传染疾病及紫癜等的辅助治疗。',
    storage: '遮光，密封保存。',
    sources: [src('广东恒健制药有限公司', 'http://www.hengjian.cn/article-28-66.html', ['usage_dosage', 'indications', 'storage'])]
  },
  {
    id: 193, name: '甲钴胺片',
    usage: '口服。通常成人一次1片（0.5mg），一日3次，可根据年龄、症状酌情增减。',
    indications: '周围神经病。',
    storage: '遮光，密封保存。',
    sources: [src('药品说明书公开资料', 'https://www.qfyy.com.cn/uploads/upload/files/20250416/f699d13407743855cd4fd0d358cca65d.pdf', ['usage_dosage', 'indications', 'storage'], 'PUBLIC_DATABASE')]
  },
  {
    id: 199, name: '复合维生素B片',
    usage: '口服，成人一次1～3片，儿童一次1～2片；一日3次。',
    indications: '预防和治疗B族维生素缺乏所致的营养不良、厌食、脚气病、糙皮病等。',
    storage: '遮光，密闭保存。',
    sources: [src('广东恒健制药有限公司', 'http://www.hengjian.cn/article-28-22.html', ['usage_dosage', 'indications', 'storage'])]
  }
]

// 禁忌、不良反应、贮藏：逐个打开生产企业、药监或公开说明书页面核对后转录。
// 与上方已有记录按 drug_id 合并；SQL 仍只写数据库空值。
const safetyRows = [
  {
    id: 109,
    indications: '适用于敏感菌所致的急性咽炎、扁桃体炎、中耳炎、支气管炎和肺炎等呼吸道感染、泌尿生殖道感染及皮肤软组织感染等。本品为口服制剂，不宜用于严重感染。',
    contraindications: '对头孢菌素过敏者及有青霉素过敏性休克或即刻反应史者禁用本品。',
    adverseReactions: '本品不良反应较轻，发生率约6%。恶心、呕吐、腹泻、上腹部不适等胃肠道反应较为常见。药疹发生率约1%～3%，个别患者可见伪膜性肠炎、嗜酸性粒细胞增多、直接Coombs试验阳性反应、周围血象白细胞及中性粒细胞减少等。少数患者可出现暂时性血尿素氮升高，血清氨基转移酶、血清碱性磷酸酶、胆红素、乳酸脱氢酶一过性升高。长期应用可能导致菌群失调、维生素缺乏或二重感染，偶见阴道念珠菌病。国内上市后不良反应报道，使用本品可能导致血尿，另曾有极少病例使用本品出现精神异常、听力减退、迟发性变态反应、过敏性休克、排尿困难、药物性溶血、心律失常等罕见不良反应。',
    storage: '密封，在凉暗（避光并不超过20℃）处保存。',
    sources: [src('浙江医药股份有限公司', 'https://www.zmc.top/upload/2024/03/06/1709686779767246kkg.pdf', ['indications', 'contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 112,
    indications: '本品适用于化脓性链球菌引起的咽炎及扁桃体炎，敏感菌所致的鼻窦炎、中耳炎、急性支气管炎、慢性支气管炎急性发作，肺炎支原体或肺炎衣原体所致的肺炎；沙眼衣原体引起的尿道炎和宫颈炎；敏感细菌引起的皮肤软组织感染。',
    contraindications: '对本品中任何成份、红霉素或其他大环内酯类药物过敏者禁用。',
    adverseReactions: '主要不良反应为腹痛、腹泻、恶心、呕吐等胃肠道反应，但发生率明显低于红霉素。偶见皮疹、皮肤瘙痒、头昏、头痛、肝功能异常（ALT及AST升高）、外周血细胞下降等。',
    storage: '遮光，密封，在干燥处保存。',
    sources: [src('浙江贝得药业有限公司', 'https://www.betterpharma.com/cn/Product_v.asp?id=5', ['indications', 'contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 117,
    contraindications: '对本品及氟喹诺酮类药过敏的患者禁用。',
    adverseReactions: '1.胃肠道反应较为常见，可表现为腹部不适或疼痛、腹泻、恶心或呕吐。2.偶可发生：癫痫发作、精神异常、烦躁不安、意识障碍、幻觉、震颤；血尿、发热、皮疹等间质性肾炎表现；静脉炎；结晶尿，多见于高剂量应用时；关节疼痛。3.少数患者可发生血清氨基转移酶升高、血尿素氮增高及周围血象白细胞降低，多属轻度，并呈一过性。4.严重和其他重要的不良反应：致残和潜在的不可逆转的严重不良反应，包括肌腱炎和肌腱断裂、周围神经病变、中枢神经系统的影响、QT间期延长、过敏反应、艰难梭菌相关性腹泻、对血糖的干扰、光敏感性/光毒性、主动脉瘤和主动脉夹层的风险。心血管系统：QT间期延长、尖端扭转型室性心动过速、室性心律失常。中枢神经系统：惊厥、中毒性精神病、震颤、躁动、焦虑、头晕、意识模糊、幻觉、妄想、抑郁、恶梦、失眠、癫痫发作。周围神经病变：感觉错乱、感觉迟钝、疼痛、烧灼感、麻刺感、麻木、无力或感觉异常、多发性神经炎。骨骼肌肉系统：关节痛、肌痛、肌无力、张力亢进、肌腱炎、肌腱断裂、重症肌无力恶化。超敏反应：荨麻疹、瘙痒及其他严重皮肤反应、呼吸困难、血管神经性水肿、心血管性虚脱、低血压、意识丧失、气道阻塞、过敏性肺炎、过敏性休克。肝胆系统：肝炎、黄疸、急性肝坏死或肝衰竭。泌尿系统：急性肾功能不全或肾衰。血液系统：贫血、血小板减少症、白细胞减少症、粒细胞减少症、全血细胞减少症等。其他：发烧、血管炎、血清病、难辨梭菌相关性腹泻、血糖紊乱、光敏感性/光毒性。',
    storage: '遮光，密封保存。',
    sources: [src('苏州第三制药厂有限责任公司', 'http://suzhoudisanzhiyao.com/Home/kangganran/736.html', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 119,
    indications: '克林霉素适用于由敏感厌氧菌引起的严重感染；也适用于由链球菌、肺炎球菌和葡萄球菌等敏感菌株引起的严重感染，但仅适用于对青霉素过敏的患者或经医生判断不宜使用青霉素的患者。由于存在结肠炎风险，医生在选用克林霉素前，应先考虑感染的严重程度以及有无毒性较低的替代药。厌氧菌感染包括严重的呼吸道感染、严重的皮肤和软组织感染、败血症、腹腔内感染、女性骨盆和生殖道感染等。应通过细菌学研究确定病原菌及其敏感性；仅用于治疗或预防已证明或高度怀疑由敏感细菌引起的感染。',
    contraindications: '对克林霉素和林可霉素有过敏史的患者禁用。',
    adverseReactions: '1.感染和侵染：艰难梭菌结肠炎。2.胃肠道：腹痛、伪膜性结肠炎、食管炎、恶心、呕吐及腹泻。伪膜性结肠炎症状可于抗菌治疗期间或治疗后出现。曾有食管溃疡、口服后出现异味或金属味的报告。3.超敏反应：最常报告全身轻度至中度麻疹样（斑丘疹）皮疹；曾观察到水泡性皮疹及荨麻疹。可能发生中毒性表皮坏死松解症等重度皮肤反应，有时致命。急性泛发性发疹性脓疱病（AGEP）、多形性红斑，部分表现为Stevens-Johnson综合征、过敏性休克、过敏反应和超敏反应等也有报告。4.皮肤和粘膜：曾有瘙痒、阴道炎、血管性水肿病例报告，罕有剥脱性皮炎。5.肝脏：曾观察到黄疸和肝功异常。6.肾脏：曾观察到氮质血症、少尿和/或蛋白尿等肾功能障碍。7.造血系统：曾有一过性嗜中性粒细胞减少症和嗜酸粒细胞增多症，另有粒细胞缺乏症和血小板减少症报告。8.免疫系统：曾有伴嗜酸性粒细胞增多和全身症状的药物反应（DRESS）病例报告。9.肌肉骨骼系统：曾有多发性关节炎病例报告。',
    storage: '密封保存。',
    sources: [src('重庆药友制药有限责任公司', 'https://www.fosunpharma.com/Upload/File/202205/1683adf368f54d0eb6ce01837d4a1bdf.PDF', ['indications', 'contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 132,
    indications: '本品为非甾体抗炎药，仅在至少一种其他非甾体抗炎药治疗失败的情况下使用。可用于慢性关节炎（如骨关节炎等）的疼痛、手术和急性创伤后的疼痛、原发性痛经的症状治疗。',
    contraindications: '已知对尼美舒利或本品中任何成份过敏者。具有对乙酰水杨酸或其它非甾体类抗炎药过敏史者（支气管痉挛、鼻炎、风疹）。禁用于冠状动脉搭桥手术（CABG）围手术期疼痛的治疗。对尼美舒利具有肝毒性反应病史者。有应用非甾体抗炎药后发生胃肠道出血或穿孔病史的患者。患有活动性消化道溃疡/出血，脑血管出血或其它活动性出血/出血性疾病者，或者既往曾复发溃疡/出血的患者。严重凝血障碍者。严重心衰患者。严重肾功能损害患者。肝功能损害患者。',
    adverseReactions: '主要有胃灼热、恶心、胃痛，但症状都很轻微、短暂，很少需要中断治疗。极少情况下，患者服药后出现过敏性皮疹。即使使用尼美舒利未产生上述副作用，也须注意到本品如同其它非甾体类抗炎药一样，可能产生头晕、嗜睡、消化道溃疡或肠胃出血以及史蒂文斯-约翰逊综合症（Stevens-Johnson Syndrome）。',
    storage: '密封，室温（10～30℃）干燥处保存。',
    sources: [src('苏州俞氏药业有限公司', 'http://www.szyspharm.com/products_detail/id/5.html', ['indications', 'contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 134,
    contraindications: '1.已知对本品过敏的患者。2.服用阿司匹林或其他非甾体类抗炎药后诱发哮喘、荨麻疹或过敏反应的患者。3.禁用于冠状动脉搭桥手术（CABG）围手术期疼痛的治疗。4.有应用非甾体抗炎药后发生胃肠道出血或穿孔病史的患者。5.有活动性消化道溃疡/出血，或者既往曾复发溃疡/出血的患者。6.重度心力衰竭患者。7.对氨基比林、非那西丁、咖啡因或苯巴比妥类药物过敏者禁用。',
    adverseReactions: '本复方所含氨基比林和非那西丁均有明显不良反应。服用氨基比林可有呕吐、皮疹、发热、大量出汗及发生口腔炎等，少数可致中性粒细胞缺乏、再生障碍性贫血、渗出性红斑、剥脱性皮炎、龟头糜烂等。长期服用非那西丁可引起肾乳头坏死、间质性肾炎并发生急性肾衰竭，甚至可能诱发肾盂癌和膀胱癌，还可造成对药物的依赖性。非那西丁还易使血红蛋白形成高铁血红蛋白，使血液的携氧能力下降，导致发绀，还可引起溶血、肝脏损害，并对视网膜有一定毒性。',
    storage: '密封，置干燥处保存。',
    sources: [src('精华制药集团股份有限公司', 'http://www.ntjhzy.com/upload/2018/11/%E4%BA%A7%E5%93%81%E7%9F%A5%E8%AF%86/%E8%A5%BF%E8%8D%AF/%E5%8E%BB%E7%97%9B%E7%89%87/%E8%AF%B4%E6%98%8E%E4%B9%A6/%E5%8E%BB%E7%97%9B%E7%89%87%E8%AF%B4%E6%98%8E%E4%B9%A6.pdf', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 141,
    contraindications: '本品禁用于以下情况：已知对多潘立酮或本品任一成份过敏者。机械性消化道梗阻，消化道出血、穿孔患者禁用。增加胃动力有可能产生危险时禁用。分泌催乳素的垂体肿瘤（催乳素瘤）、嗜铬细胞瘤、乳癌患者禁用。禁止与酮康唑口服制剂、红霉素或其他可能会延长QTc间期的CYP3A4酶强效抑制剂合用。中重度肝功能不全的患者禁用。',
    adverseReactions: '临床试验中常见或报告的不良反应包括抑郁、焦虑、性欲降低或丧失、头痛、嗜睡、静坐不能、腹泻、皮疹、瘙痒、乳房增大或男性乳腺发育、乳房压痛、溢乳、闭经、乳房疼痛、月经不调、哺乳期疾病及乏力等。非处方药使用中报告口干。上市后报告包括速发过敏反应及过敏性休克、激动、神经紧张不安、头晕、锥体外系疾病、惊厥、心源性猝死、严重室性心律失常、血管性水肿、尿潴留、肝功能检查异常、血泌乳素升高；另有口干、恶心、呕吐、腹痛、便秘、眩晕、震颤、红斑疹、多汗、失眠、心悸、心律失常、心动过速、胸闷、呼吸困难、尿频、排尿困难、肌痉挛、食欲减退等报告。',
    storage: '遮光，密封保存。',
    sources: [src('西安杨森制药有限公司', 'https://www.xian-janssen.com.cn/sites/default/files/PDF/%E5%A4%9A%E6%BD%98%E7%AB%8B%E9%85%AE%E7%89%87Rx%E6%8B%9F%E5%8D%B0%E5%88%B6%E7%89%88%E8%AF%B4%E6%98%8E%E4%B9%A6.pdf', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 142,
    indications: '本品为消化道促动力剂，主要用于功能性消化不良伴有胃灼热、嗳气、恶心、呕吐、早饱、上腹胀等消化道症状；也可用于胃食管反流性疾病、糖尿病性胃轻瘫及部分胃切除患者的胃功能障碍。',
    contraindications: '对本品过敏者禁用。',
    adverseReactions: '主要表现为腹泻、腹痛、口干、皮疹及倦怠、头晕等。偶见嗜酸性粒细胞增多、甘油三酯升高及谷草转氨酶（GOT）、谷丙转氨酶（GPT）、碱性磷酸酶（AKP）、γ-谷氨酰转肽酶（GGT）升高。',
    storage: '密闭、置阴凉干燥处（不超过20℃）保存。',
    sources: [src('江苏豪森药业集团有限公司', 'https://cn.hspharm.com/upload/file/2023/04/12/a00c0984268a4ddb988e90ff88def5ce.pdf', ['indications', 'contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 143,
    contraindications: '1.对本品中任何成份过敏者禁用。2.严重肾功能不全者（肌酐清除率<30毫升/分钟）禁用。3.低磷血症者禁用。4.病理性肌肉无力或疲乏（重症肌无力）者禁用。',
    adverseReactions: '1.偶见便秘、稀便、口干和食欲缺乏。2.大剂量服用可导致软糊状便、大便次数增多/腹泻和呕吐。3.过敏反应。',
    storage: '密封保存。',
    sources: [src('海南皇隆制药股份有限公司', 'https://www.hnhuanglong.com/uploads/20250216/36e437e27a46f896494460330fe0d7a5.pdf', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 144,
    contraindications: '对本品及所含成份过敏者禁用。',
    adverseReactions: '少数人可能产生轻度便秘。',
    storage: '密封，在干燥处保存。',
    sources: [src('海南先声药业有限公司', 'https://www.simcere.com/attached/upload/file/20260803/6392136230992594566985456.pdf', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 147,
    indications: '主治因肠道菌群失调引起的急慢性腹泻、便秘，也可用于治疗轻中型急性腹泻，慢性腹泻及消化不良、腹胀，以及辅助治疗因肠道菌群失调引起的内毒素血症。',
    contraindications: '未进行该项实验且无可靠的参考文献。',
    adverseReactions: '未发现明显不良反应。',
    storage: '于2～8℃避光保存和运输。',
    sources: [
      src('安徽省儿童医院', 'http://ahetyy.com/news_10867.html', ['contraindications', 'adverse_reactions', 'storage'], 'PUBLIC_DATABASE'),
      src('丁香园用药助手', 'https://drugs.dxy.cn/business/drug/89225.htm', ['indications'], 'PUBLIC_DATABASE')
    ]
  },
  {
    id: 148,
    contraindications: '1.对本品及所含成分过敏者禁用。2.醛固酮增多症患者禁用。',
    adverseReactions: '上市后不良反应监测数据显示本品可见以下不良反应：胃肠系统：恶心、呕吐、口干、腹痛、腹泻、便秘等；皮肤及其附件：皮疹、瘙痒、多汗等；神经系统：头晕、头痛、嗜睡、失眠、厌食，有发音困难、舌麻痹、口麻木、震颤等个例报告；全身性损害：过敏样反应、寒战、发热、水肿、乏力等，有过敏性休克的个例报告；呼吸系统：胸闷、呼吸困难、咳嗽加重、哮喘等；心血管系统：血压升高、潮红、紫绀、心悸、心动过速、心律失常等；泌尿系统：有尿频、排尿困难、尿潴留等个例报告；代谢和营养障碍：低钾血症、口渴等。',
    storage: '密封，在干燥处保存。',
    sources: [src('山西仟源医药集团股份有限公司', 'https://cy-pharm.com/storage/202312/aa716a1fa81e21c686cb62c1b9f39fae.pdf', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 149,
    contraindications: '1.孕妇及哺乳期妇女禁用。2.对本品及其成分过敏者禁用。3.对乙醇（酒精）过敏者禁用。',
    adverseReactions: '1.胃肠系统：口干、恶心、呕吐、腹胀、腹痛、腹泻等。2.皮肤及其附件：多汗、瘙痒、皮疹等。3.心血管系统：潮红、心悸、血压升高等。4.呼吸系统：胸闷、气促、呼吸困难等。5.中枢及外周神经系统：头晕、头痛、嗜睡、抽搐、颤抖、失眠、精神异常等。6.泌尿系统：尿潴留、面部水肿等。7.全身性损害：过敏样反应、过敏性休克、潮热等。',
    storage: '遮光，密封，在阴凉干燥处（不超过20℃）保存。',
    sources: [src('广西维威制药有限公司', 'http://www.huluwayaoye.com/product/114', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 150,
    english: 'Ji Zhi Tang Jiang',
    contraindications: '尚不明确。',
    adverseReactions: '尚不明确。',
    storage: '密封。',
    sources: [
      src('家庭医生在线', 'http://m.familydoctor.com.cn/ypk/Instructions/266140/', ['contraindications', 'adverse_reactions', 'storage'], 'PUBLIC_DATABASE'),
      src('重庆太极实业（集团）股份有限公司', 'https://www.sse.com.cn/disclosure/listedinfo/announcement/c/2019-11-27/600129_20191127_1.pdf', ['english_name'], 'PUBLIC_DATABASE')
    ]
  },
  {
    id: 151,
    english: 'Huoxiang zhengqi Shui',
    contraindications: '1.对本品及所含成份过敏者禁用。2.酒精过敏者禁用。',
    adverseReactions: '1.本品可能引起恶心、呕吐、皮疹、瘙痒、头晕、潮红、心悸等。2.本品含乙醇（酒精），有服用本品后出现过敏性休克的病例；乙醇与头孢菌素类、甲硝唑、替硝唑、酮康唑、呋喃唑酮等药联合使用，可出现双硫仑样反应；有过量服用本品出现抽搐的病例。',
    storage: '密封。',
    sources: [
      src('北京同仁堂科技发展股份有限公司', 'https://www.tongrentangkj.com/menu1511/kjDetail/1789.html', ['contraindications', 'adverse_reactions', 'storage']),
      src('漳州片仔癀药业股份有限公司', 'https://www.zzpzh.com/gscp/info_169.aspx?itemid=1386&lcid=15', ['english_name'])
    ]
  },
  {
    id: 152,
    contraindications: '对本品及本品成分过敏者忌服。',
    adverseReactions: '上市后监测数据显示本品可见以下胃肠道不良反应如恶心、呕吐、腹痛、腹泻、腹胀、反胃，以及皮疹、瘙痒、口干、头晕等。',
    storage: '密封，置阴凉处（不超过20℃）。',
    sources: [src('石家庄以岭药业股份有限公司', 'https://yiling.cn/pro/lianhua-qingwen-capsule/', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 174,
    contraindications: '对盐酸氨溴索或配方中其它任何成分过敏者禁用。',
    adverseReactions: '偶见皮疹、恶心、胃部不适、食欲缺乏、腹痛、腹泻。其他过敏反应，包括过敏性休克、血管性水肿、荨麻疹和瘙痒。其他胃肠道反应和呼吸、纵膈及胸部不适，包括呕吐、食欲缺乏、消化不良、口部和咽部感觉迟钝、口干咽干。神经系统紊乱如味觉异常。',
    storage: '遮光，密封保存。',
    sources: [
      src('丁香园用药助手', 'https://drugs.dxy.cn/pc/drug/MStSE3YiWTlESDplsplsHUNKzqA==', ['contraindications', 'adverse_reactions'], 'PUBLIC_DATABASE'),
      src('科普中国', 'https://cloud.kepuchina.cn/h5/detail?id=6972599146667991040', ['storage'], 'PUBLIC_DATABASE')
    ]
  },
  {
    id: 176,
    indications: '适用于缓解普通感冒及流行性感冒引起的发热、头痛、四肢酸痛、打喷嚏、流鼻涕、鼻塞、咽痛等症状。',
    contraindications: '严重肝肾功能不全者禁用。',
    adverseReactions: '有时有轻度头晕、乏力、恶心、上腹不适、口干、食欲缺乏和皮疹等，可自行恢复。',
    storage: '密闭，在阴凉（不超过20℃）干燥处保存。',
    sources: [src('湖南汉森制药股份有限公司', 'https://www.hansenzy.com/2019/pianji_1230/51.html', ['indications', 'contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 177,
    english: 'BanLanGen Granules',
    contraindications: '尚不明确。',
    adverseReactions: '尚不明确。',
    storage: '密封。',
    sources: [
      src('保定中药制药股份有限公司', 'http://www.bdzyzy.com/product/show-36.html', ['contraindications', 'adverse_reactions', 'storage']),
      src('天津太平洋制药有限公司', 'https://www.pacificphar.com/en/product_2_1.htm', ['english_name'])
    ]
  },
  {
    id: 178,
    english: 'Xiaochaihu Granule',
    contraindications: '尚不明确。',
    adverseReactions: '尚不明确。',
    storage: '密封。',
    sources: [
      src('吉林敖东延边药业股份有限公司', 'http://www.jlad.cn/products/84.asp', ['contraindications', 'adverse_reactions', 'storage']),
      src('菲律宾卫生部 Food and Drug Administration', 'https://www.fda.gov.ph/wp-content/uploads/2021/05/FDA-Advisory-No.2021-0859-A.pdf', ['english_name'], 'OFFICIAL_DATABASE')
    ]
  },
  {
    id: 179,
    contraindications: '对本品及所含成份过敏者禁用。',
    adverseReactions: '本品可能引起腹泻、腹痛、恶心、呕吐等消化道不适以及皮疹、瘙痒等过敏反应等。',
    storage: '密封保存。',
    sources: [
      src('国家药品监督管理局', 'https://www.nmpa.gov.cn/directory/web/nmpa/images/MjAxOMTqtdoxNbrFuau45ri9vP41LmRvYw==.doc', ['contraindications', 'adverse_reactions'], 'OFFICIAL_DATABASE'),
      src('中国医药信息查询平台', 'https://www.dayi.org.cn/drug/1020548.html', ['storage'], 'PUBLIC_DATABASE')
    ]
  },
  {
    id: 190,
    contraindications: '尚不明确。',
    adverseReactions: '服后偶有胃部不适、恶心、呕吐、口干、疲乏、皮疹、乳房肿胀、油脂分泌过多、脱发、体重增加等不良反应。停药后均可消失。',
    storage: '密闭保存。',
    sources: [src('四川美大康药业股份有限公司', 'http://www.medco.com.cn/product_detail/id/24.html', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 191,
    contraindications: '尚不明确。',
    adverseReactions: '推荐剂量的维生素B1几乎无毒性，过量使用可出现头痛、疲倦、烦燥、食欲缺乏、腹泻、浮肿。',
    storage: '遮光，密封保存。',
    sources: [src('广东恒健制药有限公司', 'http://www.hengjian.cn/article-28-63.html', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 192,
    contraindications: '尚不明确。',
    adverseReactions: '1.长期服用每日2～3克可引起停药后坏血病，故宜逐渐减量停药。2.长期应用大量维生素C可引起尿酸盐、半胱氨酸盐或草酸盐结石。3.过量服用（每日用量1克以上）可引起腹泻、皮肤红而亮、头痛、尿频（每日用量600mg以上）、恶心呕吐、胃痉挛。',
    storage: '遮光，密封保存。',
    sources: [src('广东恒健制药有限公司', 'http://www.hengjian.cn/article-28-66.html', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 193,
    contraindications: '禁用于对甲钴胺或处方中任何辅料有过敏史的患者。',
    adverseReactions: '在总病例15180例中，146例（0.96%）出现不良反应。胃肠道：偶有（5%～0.1%）食欲不振、恶心、呕吐、腹泻；过敏：少见（<0.1%）皮疹。',
    storage: '遮光，密封保存。',
    sources: [src('青峰医药集团有限公司', 'https://www.qfyy.com.cn/uploads/upload/files/20250416/f699d13407743855cd4fd0d358cca65d.pdf', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 199,
    contraindications: '尚不明确。',
    adverseReactions: '1.大剂量服用可出现烦躁、疲倦、食欲减退等。2.偶见皮肤潮红、瘙痒。3.尿液可能呈黄色。',
    storage: '遮光，密闭保存。',
    sources: [src('广东恒健制药有限公司', 'http://www.hengjian.cn/article-28-22.html', ['contraindications', 'adverse_reactions', 'storage'])]
  }
]

const q = (value) => `'${String(value).replace(/\\/g, '\\\\').replace(/'/g, "''")}'`
const fieldColumns = {
  english: 'english_name', usage: 'usage_dosage', indications: 'indications',
  contraindications: 'contraindications', adverseReactions: 'adverse_reactions', storage: 'storage'
}
const lines = [
  'USE allergy_llm;',
  'SET NAMES utf8mb4;',
  'START TRANSACTION;',
  ''
]

safetyRows.push(
  {
    id: 120, name: '布洛芬缓释胶囊',
    contraindications: '1.对布洛芬、本品中辅料、阿司匹林或其他非甾体抗炎药过敏者禁用。2.孕妇及哺乳期妇女禁用。3.对阿司匹林过敏的哮喘患者禁用。4.肝病、肾病及心脏疾病患者禁用。5.正在服用其他含有布洛芬或其他非甾体抗炎药，包括已知是特异性环氧化酶-2抑制剂药物的患者禁用，除非医生建议使用。6.既往有与使用非甾体类抗炎药治疗相关的上消化道出血或穿孔史者禁用。7.活动性或既往有消化性溃疡史，胃肠道出血或穿孔的患者禁用。',
    adverseReactions: '少数病人可出现恶心、呕吐、腹痛、腹泻、便秘、肠胃气胀、胃烧灼感或轻度消化不良、胃肠道溃疡及出血、转氨酶升高、头痛、头晕、耳鸣、视力模糊、精神紧张、嗜睡、下肢水肿或体重骤增。罕见皮疹、荨麻疹、瘙痒；极罕见严重皮肤过敏反应。罕见过敏性肾炎、膀胱炎、肾病综合征、肾乳头坏死或肾功能衰竭、支气管痉挛和哮喘加重。有肠道疾病既往史者有可能加重病情。极罕见造血障碍、肝病、肝功能衰竭、肝炎或严重过敏反应。非甾体抗炎药治疗有出现水肿、高血压、液体潴留和心力衰竭的报道。自身免疫性疾病患者中有发生无菌性脑膜炎症状的个案。',
    storage: '密封保存。',
    sources: [src('吉林吴太感康药业有限公司', 'http://m.wutaigroup.com/product/230.html', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 121, name: '布洛芬混悬液',
    contraindications: '1.对本品及其他非甾体抗炎药过敏者禁用。2.对阿司匹林过敏的哮喘患者禁用。',
    adverseReactions: '1.少数病人可出现恶心、呕吐、胃烧灼感或轻度消化不良、胃肠道溃疡及出血、转氨酶升高、头痛、头晕、耳鸣、视力模糊、精神紧张、嗜睡、下肢水肿或体重骤增。2.罕见皮疹、过敏性肾炎、膀胱炎、肾病综合征、肾乳头坏死或肾功能衰竭、支气管痉挛。',
    storage: '遮光、密闭，在阴凉处（不超过20℃）保存。',
    sources: [src('北京韩美药品有限公司', 'https://www.bjhanmi.com/front/cn/cpzx_1_5.jsp', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 122, name: '布洛芬颗粒',
    contraindications: '1.对其他非甾体抗炎药过敏者禁用。2.孕妇及哺乳期妇女禁用。3.对阿司匹林过敏的哮喘患者禁用。',
    adverseReactions: '1.少数病人可出现恶心、呕吐、胃烧灼感或轻度消化不良、胃肠道溃疡及出血、转氨酶升高、头痛、头晕、耳鸣、视力模糊、精神紧张、嗜睡、下肢水肿或体重骤增。2.罕见皮疹、过敏性肾炎、膀胱炎、肾病综合征、肾乳头坏死或肾功能衰竭、支气管痉挛。',
    storage: '密闭，在阴凉干燥处（不超过20℃）保存。',
    sources: [src('哈药集团世一堂制药厂', 'https://www.shiyitang.com/product/41.html', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 123, name: '对乙酰氨基酚片',
    contraindications: '严重肝肾功能不全者禁用；对本品过敏者禁用。',
    adverseReactions: '1.偶见皮疹。有报道，极少数患者使用对乙酰氨基酚可能出现致命的、严重的皮肤不良反应。2.长期大量用药会导致肝肾功能异常，过量使用对乙酰氨基酚可引起严重肝损伤。3.偶见荨麻疹、药热及粒细胞减少。',
    storage: '密封保存。',
    sources: [src('朝阳龙城制药有限公司', 'https://www.lnlczy.com/Product-Details/10.html', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 124, name: '对乙酰氨基酚混悬滴剂',
    contraindications: '1.严重肝肾功能不全者禁用。2.对对乙酰氨基酚或制剂中其他成份过敏者禁用。',
    adverseReactions: '1.偶见皮疹、荨麻疹、药热及粒细胞减少，极罕见转氨酶升高。长期大量用药会导致肝肾功能异常。2.其他不良反应包括超敏反应、过敏、痒疹、固定皮疹。3.有报道，极少数患者使用对乙酰氨基酚可能出现致命的、严重的皮肤不良反应。4.过量使用对乙酰氨基酚可引起严重肝损伤。',
    storage: '遮光，密闭保存。',
    sources: [src('东莞市人民医院', 'https://www.dgphospital.com/dgsrmyyx/ypsmscx/202211/96d37c3213c64cf0a6dd56bee3ad9861.shtml', ['contraindications', 'adverse_reactions', 'storage'], 'PUBLIC_DATABASE')]
  },
  {
    id: 125, name: '阿司匹林肠溶片',
    contraindications: '对本品和含水杨酸的物质过敏者禁用，胃十二指肠溃疡、有出血倾向的患者禁用。',
    adverseReactions: '常见的副作用为胃肠道反应，如腹痛和胃肠道轻微出血，偶尔出现恶心、呕吐和腹泻。胃出血和胃溃疡以及主要在哮喘患者出现的过敏反应（呼吸困难和皮肤反应）极少见。有报道个别病例出现肝、肾功能障碍、低血糖，以及特别严重的皮肤病变（多形性渗出性红斑）。小剂量阿司匹林能减少尿酸的排泄，对易感者可引起痛风发作。极少数病例长期服用后因胃肠道隐匿性出血导致贫血，出现黑便。出现眩晕和耳鸣时（特别是儿童和老人）可能为严重的中毒症状。',
    storage: '密封，在25℃以下保存，取出后应立即服用。',
    sources: [src('东莞市人民医院', 'https://www.dgphospital.com/m_renming_yiyuan/ypsms/202210/91009ea76e974ecf884a848d30a43531.shtml', ['contraindications', 'adverse_reactions', 'storage'], 'PUBLIC_DATABASE')]
  },
  {
    id: 126, name: '阿司匹林泡腾片',
    contraindications: '1.孕妇、哺乳期妇女禁用。2.哮喘、鼻息肉综合征、对阿司匹林和其他解热镇痛药过敏者禁用。3.血友病或血小板减少症、溃疡病活动期患者禁用。',
    adverseReactions: '1.较常见的有恶心、呕吐、上腹部不适或疼痛等胃肠道反应。2.较少见或罕见的有：胃肠道出血或溃疡，表现为血性或柏油样便，胃部剧痛或呕吐血性或咖啡样物，多见于大剂量服药患者；支气管痉挛性过敏反应，表现为呼吸困难或哮喘；皮肤过敏反应，表现为皮疹、荨麻疹、皮肤瘙痒等；血尿、眩晕和肝脏损害。',
    storage: '遮光，密封，在干燥处保存。',
    sources: [src('快速问医生药品库', 'https://yp.120ask.com/manual/22353.html', ['contraindications', 'adverse_reactions', 'storage'], 'PUBLIC_DATABASE')]
  }
)

safetyRows.push(
  {
    id: 169, name: '氯雷他定糖浆',
    contraindications: '对本品及其所含成份过敏者禁用。',
    adverseReactions: '在每天10毫升的推荐剂量下，本品未见明显的镇静作用。常见不良反应有乏力、头痛、嗜睡、口干、胃肠道不适包括恶心、胃炎以及皮疹等。罕见不良反应有脱发、过敏反应、肝功能异常、心动过速及心悸等。',
    storage: '遮光、密封保存。',
    sources: [src('药智数据', 'https://db.yaozh.com/instruct/3604898072037504.html', ['contraindications', 'adverse_reactions', 'storage'], 'PUBLIC_DATABASE')]
  },
  {
    id: 170, name: '盐酸西替利嗪片',
    contraindications: '1.对本品成份、羟嗪或任何其他哌嗪衍生物过敏者禁用。2.严重肾功能损害患者（肌酐清除率低于10ml/min）禁用。3.本品含有乳糖。有罕见的遗传性半乳糖不耐受、Lapp乳糖酶缺陷或葡萄糖-半乳糖吸收不良综合征的患者不可服用。',
    adverseReactions: '偶有轻微和短暂不良反应，如头痛、头晕、嗜睡、激动不安、口干、腹部不适；罕有过敏反应。临床研究报告嗜睡、疲劳、麻木、注意力障碍、头晕、头痛等中枢神经系统反应，个别出现排尿障碍、调节紊乱、口干或肝功能受损。原研产品临床研究中发生率至少1%的副作用包括嗜睡、头痛、头晕、咽炎、口干、恶心、腹痛、疲劳。上市后报告还包括心动过速、血小板减少、感觉异常、惊厥、震颤、视力障碍、腹泻、排尿困难、尿潴留、瘙痒、皮疹、荨麻疹、血管神经性水肿、水肿、超敏反应、过敏性休克、肝功能异常、激越、意识错乱、抑郁、幻觉、失眠等；停用西替利嗪后有瘙痒和/或荨麻疹报告。',
    storage: '遮光，密封，在25℃以下干燥处保存。',
    sources: [src('成都恒瑞制药有限公司', 'https://www.santao.com.cn/index.php?m=content&c=index&a=show&catid=18&id=17', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 171, name: '马来酸氯苯那敏片',
    contraindications: '尚不明确。',
    adverseReactions: '主要不良反应为嗜睡、口渴、多尿、咽喉痛、困倦、虚弱感、心悸、皮肤瘀斑、出血倾向。',
    storage: '遮光，密封保存。',
    sources: [src('浙江海派医药有限公司', 'https://com.zjhpyy.cn/goods/820.jhtml', ['contraindications', 'adverse_reactions', 'storage'], 'PUBLIC_DATABASE')]
  },
  {
    id: 175, name: '右美沙芬愈创甘油醚糖浆',
    contraindications: '对氢溴酸右美沙芬或愈创木酚甘油醚过敏者禁用。',
    adverseReactions: '可见头晕、头痛、嗜睡、易激动、嗳气、食欲缺乏、便秘、恶心、皮肤过敏等，停药后上述反应可自行消失。',
    storage: '遮光，密封，在阴凉处保存。',
    sources: [src('史达德药业（北京）有限公司', 'https://www.stadabeijing.com/public/pdf/sdg-info.pdf', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 181, name: '盐酸二甲双胍缓释片',
    contraindications: '严重的肾功能衰竭（eGFR<45mL/min/1.73m²）；可能影响肾功能的急性病情，如脱水、严重感染、休克；可造成组织缺氧的疾病，例如失代偿性心力衰竭、呼吸衰竭、近期发作的心肌梗死和休克；严重感染和外伤、外科大手术、临床有低血压和缺氧等；已知对盐酸二甲双胍和本品中任何成份过敏；任何急性代谢性酸中毒，包括乳酸酸中毒、糖尿病酮症酸中毒；糖尿病昏迷前驱期；肝功能不全、急性酒精中毒、酗酒；维生素B12、叶酸缺乏未纠正者。',
    adverseReactions: '初始治疗时最常见恶心、呕吐、腹泻、腹痛和食欲不振，大多数患者通常可自行缓解。十分常见胃肠道异常；常见味觉障碍。十分罕见乳酸酸中毒、肝功能检查异常或肝炎、皮肤反应如红斑、瘙痒、荨麻疹。长期服用二甲双胍可能减少维生素B12吸收。其他可能出现胃胀、乏力、消化不良、腹部不适、头痛、大便异常、便秘、腹胀、低血糖、肌痛、头昏、头晕、指甲异常、皮疹、出汗增加、胸部不适、寒战、流感症状、潮热、心悸、体重减轻等。',
    storage: '密封保存。',
    sources: [src('成都恒瑞制药有限公司', 'https://www.santao.com.cn/index.php?m=content&c=index&a=show&catid=12&id=8', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 183, name: '阿卡波糖片',
    contraindications: '1.对阿卡波糖和/或非活性成分过敏者。2.有明显消化和吸收障碍的慢性胃肠功能紊乱患者禁用，尤其是炎症性肠病。3.患有由于肠胀气而可能恶化的疾患，如胃心综合征、严重的疝气、肠梗阻或有肠梗阻倾向、肠溃疡的病人禁用。4.严重肾功能损害（肌酐清除率＜25ml/min）的患者禁用。5.严重肝病（严重肝功能不全）和肝硬化。6.糖尿病酮症酸中毒。',
    adverseReactions: '十分常见胃肠胀气；常见腹泻、胃肠道和腹部疼痛、水肿；偶见恶心呕吐、消化不良、肝酶升高；罕见黄疸。上市后监测有血小板减少、过敏反应（皮疹、红斑、荨麻疹）、不完全肠梗阻、肠梗阻或肠壁囊样积气症、肝炎、急性全身发疹性脓包性皮病等报告。已有肝病、肝功能异常和肝损伤的上市后报告。不遵守规定饮食时胃肠道副作用可能加重；接受每日150至300mg治疗的患者中观察到个别一过性肝功能检查异常。',
    storage: '遮光，密封，在25℃以下保存。当温度高于25℃、相对湿度高于60%时，没有包装的药片会发生变色，因此药片应在从包装中取出后尽快服用。放在儿童触及不到的地方。',
    sources: [src('成都恒瑞制药有限公司', 'http://www.santao.com.cn/index.php?m=content&c=index&a=show&catid=12&id=85', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 186, name: '甲巯咪唑片',
    contraindications: '哺乳期妇女禁用。',
    adverseReactions: '较多见皮疹或皮肤瘙痒及白细胞减少；较少见严重的粒细胞缺乏症；可能出现再生障碍性贫血；还可能致味觉减退、恶心、呕吐、上腹部不适、关节痛、头晕头痛、脉管炎、红斑狼疮样综合征。罕致肝炎、间质性肺炎、肾炎和累及肾脏的血管炎，少见致血小板减少、凝血酶原减少或因子Ⅶ减少。',
    storage: '密闭保存。',
    sources: [src('药智数据', 'https://db.yaozh.com/instruct/16287.html', ['contraindications', 'adverse_reactions', 'storage'], 'PUBLIC_DATABASE')]
  }
)

safetyRows.push(
  {
    id: 101, name: '阿莫西林颗粒',
    contraindications: '对青霉素过敏或青霉素皮肤试验阳性反应者禁用。',
    adverseReactions: '1.恶心、呕吐、腹泻及假膜性肠炎等胃肠道反应。2.皮疹、药物热和哮喘等过敏反应。3.贫血、血小板减少、嗜酸性粒细胞增多等。4.血清氨基转移酶可轻度增高。5.由念珠菌或耐药菌引起的二重感染。6.偶见兴奋、焦虑、失眠、头晕以及行为异常等中枢神经系统症状。',
    storage: '避光，密封保存。',
    sources: [src('石药集团中诺药业（石家庄）有限公司', 'https://www.e-cspc.com/upload/%E6%8A%97%E6%84%9F%E6%9F%93%E8%8D%AF%E5%93%81/files/0.125g%E9%98%BF%E8%8E%AB%E9%A2%97%E7%B2%92%E8%AF%B4%E6%98%8E%E4%B9%A6.pdf', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 103, name: '氨苄西林胶囊',
    contraindications: '1.对青霉素类、头孢菌素类药物过敏者或青霉素皮肤试验阳性患者禁用。2.尿酸性肾结石、痛风急性发作患者禁用。3.活动性消化道溃疡患者禁用。',
    adverseReactions: '1.本品不良反应与青霉素相仿，以过敏反应较为常见。皮疹是最常见的反应，多发生于用药后5天，呈荨麻疹或斑丘疹；亦可发生间质性肾炎；过敏性休克偶见。2.胃肠道反应如舌炎、胃炎、恶心、呕吐、肠炎、腹泻及轻度腹痛等也较多见。3.粒细胞和血小板减少偶见于应用氨苄西林的病人。抗生素相关性肠炎少见，少数病人出现血清丙氨酸氨基转移酶（ALT）升高。',
    storage: '遮光，密封，在干燥处保存。',
    sources: [src('广州白云山医药集团股份有限公司白云山制药总厂', 'https://byszc.com/upfile/2018/04/20180418100546_972.pdf', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 104, name: '青霉素V钾片',
    contraindications: '青霉素皮试阳性反应者、对本品及其他青霉素类药物过敏者及传染性单核细胞增多症患者禁用。',
    adverseReactions: '1.常见恶心、呕吐、上腹部不适、腹泻等胃肠道反应及黑毛舌。2.过敏反应：皮疹（尤其易发生于传染性单核细胞增多症者）、荨麻疹及其他血清病样反应、喉水肿、药物热和嗜酸粒细胞增多等。3.二重感染：长期或大量服用本品可致耐青霉素金黄色葡萄球菌、革兰阴性杆菌或白念珠菌感染（舌苔呈棕色甚至黑色）。4.少见溶血性贫血、血清氨基转移酶一过性升高、白细胞减少、血小板减少、神经毒性和肾毒性等。',
    storage: '贮藏于25℃以下，避光防潮。',
    sources: [src('医库（MedTool）医药百科', 'http://drugs.meditool.cn/Drugtype/druginfo?datatype=0&druginfoid=78666&msgtype=1', ['contraindications', 'adverse_reactions', 'storage'], 'PUBLIC_DATABASE')]
  },
  {
    id: 106, name: '头孢克肟分散片',
    contraindications: '对本品及其成份或其他头孢菌素类药物过敏者禁用。',
    adverseReactions: '临床研究资料表明，本品主要不良反应为包括腹泻等消化道反应（0.87%）、皮疹等皮肤症状（0.23%）、临床检查值异常（包括GPT升高0.61%、GOT升高0.45%、嗜酸细胞增多0.20%等）。严重不良反应包括休克（<0.1%）、过敏样症状（<0.1%）、皮肤粘膜眼症候群（Stevens-Johnson症候群0.1%）、中毒性表皮坏死症（Lyell症候群<0.1%）、粒细胞缺乏症、溶血性贫血、血小板减少、全血细胞减少、急性肾功能不全、伪膜性结肠炎、间质性肺炎及PIE症候群（均<0.1%）。其他不良反应包括皮疹、荨麻疹、红斑、瘙痒、发热、浮肿、嗜酸细胞增多、粒细胞减少、GOT升高、GPT升高、AL-P升高、黄疸、BUN升高、腹泻、胃部不适、恶心、呕吐、腹痛、食欲不振、便秘、口腔炎、口腔念球菌症、维生素K缺乏症、维生素B缺乏症、头痛、头晕等。',
    storage: '遮光，密封，在阴凉处（不超过20℃）保存。',
    sources: [src('广州白云山医药集团股份有限公司白云山制药总厂', 'https://www.byszc.com/upfile/2018/04/20180417113741_249.pdf', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 111, name: '阿奇霉素颗粒',
    contraindications: '对阿奇霉素、红霉素或其他任何一种大环内酯类药物过敏者禁用。',
    adverseReactions: '本品一般耐受性良好，不良反应发生率较低，多为轻到中度可逆性反应。常见不良反应有胃肠道反应（腹泻、恶心、腹痛、稀便、呕吐等）、皮肤反应（皮疹、瘙痒等）及其他反应（厌食、阴道炎、头晕或呼吸困难等）。临床中还观察到消化不良、胃肠胀气、粘膜炎、口腔念珠菌病、胃炎、头痛、嗜睡、支气管痉挛、味觉异常等<1%的不良反应。上市后口服制剂还观察到关节痛、血管神经性水肿、荨麻疹、光过敏、心律不齐、室性心动过速、伪膜性肠炎、舌染色、间质性肾炎、急性肾衰、血小板减少、肝炎和胆汁郁积性黄疸、严重皮肤反应、听力损害等。实验室检查异常包括血清ALT、AST、肌酐、LDH、胆红素及碱性磷酸酶升高，白细胞、中性粒细胞及血小板计数减少。',
    storage: '密封，在干燥处保存。',
    sources: [src('天地恒一制药股份有限公司', 'https://www.hinye.com/drug_detail/1767837823988989952.html', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 114, name: '红霉素肠溶片',
    contraindications: '对本品及其他大环内酯类药物过敏者禁用。',
    adverseReactions: '1.胃肠道反应有腹泻、恶心、呕吐、中上腹痛、口舌疼痛、胃纳减退等，其发生率与剂量大小有关。2.肝毒性少见，患者可有乏力、恶心、呕吐、腹痛、发热及肝功能异常，偶见黄疸等。3.大剂量（≥4g/日）应用时，尤其肝、肾疾病患者或老年患者，可能引起听力减退，主要与血药浓度过高（>12mg/L）有关，停药后大多可恢复。4.过敏反应表现为药物热、皮疹、嗜酸性粒细胞增多等，发生率约0.5%～1%。5.其他，偶有心律失常，口腔或阴道念珠菌感染。',
    storage: '密封，在干燥处保存。',
    sources: [src('海南制药厂有限公司制药二厂', 'http://www.hnzyec.com/uploads/editor/file/20250604/1749025416548927.pdf', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 118, name: '甲硝唑片',
    contraindications: '有活动性中枢神经系统疾患和血液病者禁用。',
    adverseReactions: '15～30%病例出现不良反应，以消化道反应最为常见，包括恶心、呕吐、食欲不振、腹部绞痛，一般不影响治疗；神经系统症状有头痛、眩晕，偶有感觉异常、肢体麻木、共济失调、多发性神经炎等，大剂量可致抽搐。少数病例发生荨麻疹、潮红、瘙痒、膀胱炎、排尿困难、口中金属味及白细胞减少等，均属可逆性，停药后自行恢复。',
    storage: '遮光，密封保存。',
    sources: [src('湖南汉森制药股份有限公司', 'https://www.hansenzy.com/2019/pianji_1230/57.html', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 195, name: '丙戊酸钠片',
    contraindications: '有药源性黄疸个人史或家族史者，有肝病或明显肝功能损害者禁用。有血液病，肝病史，肾功能损害，器质性脑病时慎用。',
    adverseReactions: '1.常见不良反应表现为腹泻、消化不良、恶心、呕吐、胃肠道痉挛，可引起月经周期改变。2.较少见短暂的脱发、便秘、倦睡、眩晕、疲乏、头痛、共济失调、轻微震颤、异常兴奋、不安和烦躁。3.长期服用偶见胰腺炎及急性肝坏死。4.可使血小板减少引起紫癜、出血和出血时间延长，应定期检查血相。5.对肝功能有损害，引起血清碱性磷酸酶和氨基转移酶升高，服用2个月要检查肝功能。6.偶有过敏。7.偶有听力下降和可逆性听力损坏。',
    storage: '密封，在干燥处保存（开瓶后注意密封）。',
    sources: [src('东莞市人民医院', 'https://www.dgphospital.com/dgsrmyyx/ypsmscx/202210/7d8cb81c94694db28876eb273ef20d6e.shtml', ['contraindications', 'adverse_reactions', 'storage'], 'PUBLIC_DATABASE')]
  },
  {
    id: 196, name: '地西泮片',
    contraindications: '孕妇、妊娠期妇女、新生儿禁用或慎用。',
    adverseReactions: '1.常见的不良反应有嗜睡、头昏、乏力等，大剂量可有共济失调、震颤。2.罕见的有皮疹、白细胞减少。3.个别病人发生兴奋、多语、睡眠障碍，甚至幻觉；停药后上述症状很快消失。4.长期连续用药可产生依赖性和成瘾性，停药可能发生撤药症状，表现为激动或忧郁。',
    storage: '密封保存。',
    sources: [src('东莞市人民医院', 'https://www.dgphospital.com/dgsrmyyx/ypsmscx/202210/610426001a284e1c8b8192b805b8e9d0.shtml', ['contraindications', 'adverse_reactions', 'storage'], 'PUBLIC_DATABASE')]
  },
  {
    id: 197, name: '艾司唑仑片',
    contraindications: '慎用者：1.中枢神经系统处于抑制状态的急性酒精中毒。2.肝肾功能损害。3.重症肌无力。4.急性或易于发生的闭角型青光眼发作。5.严重慢性阻塞性肺部病变。',
    adverseReactions: '1.常见的不良反应有口干、嗜睡、头昏、乏力等，大剂量可有共济失调、震颤。2.罕见的有皮疹、白细胞减少。3.个别病人发生兴奋、多语、睡眠障碍，甚至幻觉，停药后上述症状很快消失。4.有依赖性，但较轻，长期应用后停药可能发生撤药症状，表现为激动或忧郁。5.首次服用本品初期可能出现过敏性休克（严重过敏反应）和血管性水肿（严重面部浮肿）。服用本品可能引起睡眠综合症行为，包括驾车梦游、梦游做饭和吃东西等潜在危险行为。',
    storage: '遮光，密封保存。',
    sources: [src('新乡市常乐制药有限责任公司', 'http://www.xxclzy.com/product/50.html', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 198, name: '苯妥英钠片',
    contraindications: '对乙内酰脲类药有过敏史或阿斯综合征、Ⅱ～Ⅲ度房室阻滞、窦房结阻滞、窦性心动过缓等心功能损害者禁用。',
    adverseReactions: '本品副作用小，常见齿龈增生，儿童发生率高，应加强口腔卫生和按摩齿龈。长期服用后或血药浓度达30μg/ml可能引起恶心、呕吐甚至胃炎，饭后服用可减轻。神经系统不良反应与剂量相关，常见眩晕、头痛，严重时可引起眼球震颤、共济失调、语言不清和意识模糊，调整剂量或停药可消失；较少见的有头晕、失眠、一过性神经质、颤搐、舞蹈症、肌张力不全、震颤、扑翼样震颤等。可影响造血系统，致粒细胞和血小板减少，罕见再障；常见巨幼红细胞性贫血。可引起过敏反应，常见皮疹伴高烧，罕见严重皮肤反应，如剥脱性皮炎、多形糜烂性红斑、系统性红斑狼疮和致死性肝坏死、淋巴系统何杰金病等。小儿长期服用可加速维生素D代谢造成软骨病或骨质异常；孕妇服用偶致畸胎；可抑制抗利尿激素和胰岛素分泌使血糖升高，有致癌的报道。',
    storage: '遮光，密封保存。',
    sources: [src('东莞市人民医院', 'https://www.dgphospital.com/dgsrmyyx/ypsmscx/202210/4dad3c0722d548cfb46159240d3b3945.shtml', ['contraindications', 'adverse_reactions', 'storage'], 'PUBLIC_DATABASE')]
  }
)

safetyRows.push(
  {
    id: 146, name: '开塞露',
    contraindications: '尚不明确。',
    adverseReactions: '尚不明确。',
    storage: '避光，密封，在干燥处保存。',
    sources: [src('广东恒健制药有限公司', 'http://www.hengjian.cn/article-31-96.html', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 153, name: '硝苯地平缓释片',
    contraindications: '对本品过敏者禁用。',
    adverseReactions: '1.肝脏：偶尔出现黄疸及谷氨酸草酰乙酸氨基转移酶、谷氨酸丙酮酸氨基转移酶升高。2.循环系统：偶尔出现胸部疼痛、头痛、脸红、眼花、心悸、血压下降至正常以下、下肢浮肿等。3.过敏症：偶尔出现荨麻疹、瘙痒等过敏症状。4.消化系统：偶尔出现腹痛、恶心、食欲不振、便秘等症。5.口腔：可能出现牙龈肥厚。6.代谢异常：偶尔出现高血糖症状。',
    storage: '遮光，密封保存。',
    sources: [src('浙江泰利森药业有限公司', 'http://tailison.com/product/171.html', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 155, name: '缬沙坦胶囊',
    contraindications: '对缬沙坦或者本品中其他任何赋形剂过敏者。妊娠。目前尚无重度肾功能损害（肌酐清除率<30ml/min）患者的用药数据。不能在糖尿病患者合用本品与阿利吉仑。',
    adverseReactions: '临床研究与上市后经验报告的不良反应包括：血液和淋巴系统疾病（血红蛋白减少、红细胞压积减少、中性粒细胞减少、血小板减少）；免疫系统疾病（超敏反应，包括血清病）；代谢和营养障碍（高钾血症）；耳和内耳迷路疾病（眩晕）；血管疾病（血管炎）；呼吸系统、胸部和纵隔疾病（咳嗽）；胃肠机能紊乱（腹痛）；肝胆疾病（肝功能检查结果异常，包括血胆红素水平升高）；皮肤和皮下组织疾病（血管性水肿、皮疹、瘙痒、大疱性皮炎）；肌肉骨骼和结缔组织疾病（肌痛）；肾和泌尿系统疾病（肾衰竭和肾功能损害、血清肌酐升高）；全身性疾病和给药部位反应（疲劳）。临床试验中还观察到关节痛、无力、背痛、腹泻、头晕、头痛、失眠、性欲降低、恶心、水肿、咽炎、鼻炎、窦炎、上呼吸道感染、病毒感染、心悸、便秘、口干、消化不良、肠胃胀气、肌肉痉挛、焦虑、感觉异常、嗜睡、呼吸困难、阳痿、胸痛、晕厥、厌食、呕吐。上市后还收到血管性水肿、肝酶升高、肝炎、肾功能损害、肾衰竭、高钾血症、脱发、大疱性皮炎、血小板减少、血管炎及横纹肌溶解的罕见病例报告。',
    storage: '遮光，密封，在30℃以下保存。',
    sources: [src('北京诺华制药有限公司', 'https://www.e-leaflet-novartis.com.cn/nh-mobile/v1/file/access/manual/9103276-E1_CN_LFT_P02_1717335879843.pdf', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 159, name: '富马酸比索洛尔片',
    contraindications: '比索洛尔禁用于以下患者：1.急性心力衰竭或处于心力衰竭失代偿期需用静注正性肌力药物治疗的患者。2.心源性休克者。3.二度或三度房室传导阻滞者（未安装心脏起搏器）。4.病窦综合征患者。5.窦房阻滞者。6.引起症状的心动过缓者。7.有症状的低血压。8.严重支气管哮喘。9.严重的外周动脉闭塞疾病和雷诺氏综合征患者。10.未经治疗的嗜铬细胞瘤患者。11.代谢性酸中毒患者。12.已知对比索洛尔及其衍生物或本品任何成分过敏的患者。',
    adverseReactions: '常见：头晕、头痛、主诉胃肠道病症（如恶心、呕吐、腹泻、便秘）、疲劳、衰弱（慢性心力衰竭患者中）；十分常见：心动过缓（慢性心力衰竭患者中）；偶见：房室传导障碍、心动过缓（高血压或心绞痛患者中）、既有心力衰竭恶化、体位性低血压、支气管痉挛（支气管哮喘或气道阻塞性疾病史患者）、肌肉无力和痉挛、抑郁、睡眠障碍；罕见：甘油三酯升高、肝酶升高、泪液分泌减少、结膜炎、听力障碍、晕厥、过敏反应（瘙痒、潮红、皮疹）、脱发、勃起功能障碍、梦魇、幻觉。β受体阻滞剂可能会引起或加重银屑病，或引起银屑病样皮疹。',
    storage: '25℃以下保存。',
    sources: [src('北京华素制药股份有限公司', 'https://www.sihuan.com.cn/upload/yaopin/%E5%AF%8C%E9%A9%AC%E9%85%B8%E6%AF%94%E7%B4%A2%E6%B4%9B%E5%B0%94%E7%89%87%E8%AF%B4%E6%98%8E%E4%B9%A6.pdf', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 164, name: '单硝酸异山梨酯缓释片',
    contraindications: '对本品任一成份过敏者；肥厚性阻塞性心肌病；缩窄性心包炎；限制型心肌病；心包填塞；急性循环衰竭（休克、血管性虚脱）；心源性休克（除采用适当措施保证舒张末期压足够高外）；严重低血压（收缩压低于90mmHg）；颅内压增高者；严重贫血患者；青光眼患者；硝酸盐治疗期间伴随使用5型磷酸二酯酶抑制剂，如西地那非；急性心肌梗塞伴低充盈压（除非在有持续血液动力学监护条件下的监护病室使用）。',
    adverseReactions: '开始治疗时可能会发生头痛，但通常在继续治疗1-2周后消失；通过起始使用30mg（最初2～4天）然后逐渐递增剂量可使头痛发生的可能性降到最低。血压下降可导致反射性心动过速、头晕和晕厥。有使用有机硝酸盐出现严重低血压的报道，包括恶心、呕吐、坐立不安、苍白、多汗。罕见严重低血压导致心绞痛症状加重，以及硝酸盐诱导的括约肌松弛引起的心口炽热。常见（≥1%，<10%）：头痛、头晕、低血压、心动过速、恶心；偶见（≥0.1%，<1%）：呕吐、腹泻；罕见（≥0.01%，<0.1%）：虚脱现象（常伴心动过缓和晕厥）、皮疹、瘙痒、剥脱性皮炎；十分罕见（<0.01%）：肌痛。',
    storage: '遮光，密封保存。',
    sources: [src('阿斯利康制药有限公司', 'http://xayxfw.com/cn/hlyy/info_37.aspx?itemid=22831', ['contraindications', 'adverse_reactions', 'storage'], 'PUBLIC_DATABASE')]
  },
  {
    id: 167, name: '琥珀酸美托洛尔缓释片',
    contraindications: '心源性休克。病态窦房结综合征。Ⅱ、Ⅲ度房室传导阻滞。不稳定的、失代偿性心力衰竭患者（肺水肿、低灌注或低血压），持续地或间歇地接受β受体激动剂正变力性治疗的患者。有症状的心动过缓或低血压。本品不可给予心率<45次/分、P-Q间期>0.24秒或收缩压<100mmHg的怀疑急性心肌梗死的患者。伴有坏疽危险的严重外周血管疾病患者。对本品中任何成份或其它β受体阻滞剂过敏者。',
    adverseReactions: '不良反应发生率约为10%，通常与剂量有关。十分常见：疲劳；常见：头晕、头痛、肢端发冷、心动过缓、心悸、运动时呼吸短促、腹痛、恶心、呕吐、腹泻、便秘；偶见：感觉异常、抑郁、梦魇、睡眠障碍、心力衰竭暂时恶化、急性心肌梗死患者心源性休克、支气管痉挛、皮肤超敏反应、胸痛、水肿、体重增加；罕见：血小板减少症、记忆力损害、意识模糊、幻觉、神经质、焦虑、味觉改变、视觉损害、干眼和/或刺激性眼病、耳鸣、房室传导时间延长、心律失常、晕厥、转氨酶升高、银屑病加重、光敏反应、多汗、脱发、可逆性性功能异常；未知：注意力损害、肌肉疼痛性痉挛、结膜炎样症状、坏疽、鼻炎、口干、肝炎、关节痛。',
    storage: '遮光，密封保存。',
    sources: [src('AstraZeneca AB（阿斯利康）', 'http://116.62.121.189/docs/%E5%80%8D%E4%BB%96%E4%B9%90%E5%85%8B%E7%BC%93%E9%87%8A%E7%89%87_.pdf', ['contraindications', 'adverse_reactions', 'storage'], 'PUBLIC_DATABASE')]
  },
  {
    id: 168, name: '氯雷他定片',
    contraindications: '对本品中的成份过敏者禁用。',
    adverseReactions: '在每天10mg的推荐剂量下，本品未见明显的镇静作用。常见不良反应有乏力、头痛、嗜睡、口干、胃肠道不适包括恶心、胃炎以及皮疹等。罕见不良反应有脱发、过敏反应、肝功能异常、心动过速及心悸等。约有90000名患者参加的临床试验中还发生发生率小于2%的不良反应：流泪、流涎、潮红、感觉迟钝、阳痿、多汗、血管神经性水肿、虚弱、背痛、视物模糊、胸痛、耳痛、眼痛、腿部抽筋、抑郁、寒颤、耳鸣、病毒感染、体重增加、高血压、低血压、室上性快速性心律失常、晕厥、眼睑痉挛、眩晕、感觉异常、震颤、消化不良、胃胀、味觉改变、食欲改变、便秘、腹泻、呃逆、牙痛、呕吐、关节炎、肌痛、激动、健忘、焦虑、精神错乱、性欲下降、注意力不集中、失眠、易怒、乳房痛、痛经、月经过多、阴道炎、支气管炎、支气管痉挛、咳嗽、呼吸困难、鼻出血、咯血、喉炎、鼻干、咽炎、鼻窦炎、喷嚏、真皮炎、毛发干燥、皮肤干燥、光敏反应、瘙痒症、紫癜、风疹、尿频、尿液外观颜色改变、尿失禁、尿潴留；还可偶发乳腺增生、多形红斑、周围性水肿、癫痫。',
    storage: '遮光，密封保存。',
    sources: [src('西安杨森制药有限公司', 'https://www.xian-janssen.com.cn/sites/default/files/PDF/xi_si_min_zui_xin_ni_yin_zhi_ban_shuo_ming_shu_.pdf', ['contraindications', 'adverse_reactions', 'storage'])]
  }
)

safetyRows.push(
  {
    id: 127, name: '双氯芬酸钠缓释片',
    contraindications: '对本药品活性成分或任何辅料过敏者。活动期胃或肠道溃疡，出血或穿孔的患者。妊娠后三个月。严重的肝、肾和心脏功能衰竭患者。与其它非甾体抗炎药一样，本品不适用于那些曾因服乙酰水杨酸或其它含有前列腺素合成酶抑制剂的药物而诱发哮喘、荨麻疹或急性鼻炎的患者。',
    adverseReactions: '常见（≥1/100，<1/10）：头痛、头晕、眩晕、恶心、呕吐、腹泻、消化不良、腹痛、胃气胀、食欲减退、转氨酶升高、皮疹。罕见（≥1/10000，<1/1000）：超敏反应、过敏性和类过敏反应（包括低血压和休克）、嗜睡、哮喘（包括呼吸困难）、胃炎、胃肠道出血、呕血、便血、黑便、胃肠道溃疡（伴或不伴出血或穿孔）、肝炎、黄疸、肝功能紊乱、荨麻疹、浮肿。十分罕见（<1/10000）：血小板减少、白细胞减少、贫血（包括溶血性和再生障碍性贫血）、粒细胞缺乏症；血管神经性水肿（包括面部浮肿）；定向障碍、抑郁、失眠、梦魇、易怒、精神障碍；感觉异常、记忆缺陷、抽搐、焦虑、震颤、无菌性脑膜炎、味觉异常、脑血管意外；视觉障碍、视物模糊、复视；耳鸣、听力损害；心悸、胸痛、心衰、心肌梗死；高血压、脉管炎；肺炎；结肠炎（包括出血性结肠炎和加重的溃疡性结肠炎和Crohn氏病）、便秘、舌炎、食管功能障碍、隔膜样肠管狭窄、胰腺炎；爆发型肝炎；大疱疹、湿疹、红斑、多型性红斑、Stevens-Johnson综合征、中毒性表皮坏死溶解（Lyell氏综合征）、剥脱性皮炎、脱发、光敏反应、紫癜、过敏性紫癜、瘙痒；急性肾衰、血尿、蛋白尿、肾病综合征、间质性肾炎、肾乳头坏死。',
    storage: '密闭保存。避免儿童误取。',
    sources: [src('北京诺华制药有限公司', 'https://www.yaopinnet.com/sms_pdf/H10980297q.pdf', ['contraindications', 'adverse_reactions', 'storage'], 'PUBLIC_DATABASE')]
  },
  {
    id: 128, name: '双氯芬酸钠肠溶片',
    contraindications: '对本品过敏者禁用。对阿司匹林或其他非甾体抗炎药引起哮喘、荨麻疹或其他变态反应的患者禁用。本品不得用于12个月以下的儿童。胃或肠道溃疡者禁用。',
    adverseReactions: '（1）胃肠反应：为最常见的不良反应，约见于10%服药者，主要为胃不适、烧灼感、返酸、纳差、恶心等，停药或对症处理即可消失。其中少数可出现溃疡、出血、穿孔；（2）神经系统表现有头痛、眩晕、嗜睡、兴奋等；（3）引起浮肿、少尿，电解质紊乱等不良反应，轻者停药并相应治疗后可消失；（4）其他少见的有血清转氨酶一过性升高，极个别出现黄疸、皮疹、心律失常、粒细胞减少、血小板减少等，停药后均可恢复。',
    storage: '遮光，密封保存。',
    sources: [src('海南制药厂有限公司制药二厂', 'http://www.hnzyec.com/uploads/editor/file/20250604/1749025670746916.pdf', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 130, name: '吲哚美辛肠溶片',
    contraindications: '活动性溃疡病、溃疡性结肠炎及病史者，癫痫，帕金森病及精神病患者，肝肾功能不全者，对本品或对阿司匹林或其他非甾体抗炎药过敏者，血管神经性水肿或支气管哮喘者禁用。',
    adverseReactions: '本品的不良反应较多。①胃肠道：出现消化不良、胃痛、胃烧灼感、恶心反酸等症状，出现溃疡、胃出血及胃穿孔。②神经系统：出现头痛、头晕、焦虑及失眠等，严重者可有精神行为障碍或抽搐等。③肾：出现血尿、水肿、肾功能不全，在老年人多见。④各型皮疹，最严重的为大疱性多形红斑（Stevens-Johnson综合征）。⑤造血系统受抑制而出现再生障碍性贫血，白细胞减少或血小板减少等。⑥过敏反应，哮喘，血管性水肿及休克等。',
    storage: '遮光，密封保存。',
    sources: [src('海南制药厂有限公司制药二厂', 'http://hnzyec.com/uploads/editor/file/20250604/1749025917426381.pdf', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 136, name: '奥美拉唑镁肠溶片',
    contraindications: '1.已知对奥美拉唑、其他苯并咪唑类或本品中任何其他成份过敏者禁用。超敏反应可能包括速发过敏反应、过敏性休克、血管性水肿、支气管痉挛、间质性肾炎和荨麻疹。2.与其它质子泵抑制剂一样，奥美拉唑不应与奈非那韦合用。',
    adverseReactions: '临床试验中发生率≥2%的不良反应包括头痛（6.9%）、腹痛（5.2%）、恶心（4.0%）、腹泻（3.7%）、呕吐（3.2%）和胃肠胀气（2.7%）；发生率≥1%的包括反酸（1.9%）、上呼吸道感染（1.9%）、便秘（1.5%）、头晕（1.5%）、皮疹（1.5%）、乏力（1.3%）、背痛（1.1%）和咳嗽（1.1%）。上市后报告的不良反应包括：全身性疾病（速发过敏反应、过敏性休克、血管性水肿、支气管痉挛、间质性肾炎、荨麻疹、发热、疼痛、疲乏、不适）；心血管系统（胸痛、心绞痛、心动过速、心动过缓、心悸、血压升高、外周水肿）；内分泌系统（男性乳房发育）；胃肠道系统（胰腺炎、厌食、肠易激、粪便变色、食管念珠菌病、舌黏膜萎缩、口炎、口干、腹胀、显微镜下结肠炎、胃底腺息肉）；肝胆系统（肝衰竭、肝坏死、肝性脑病、肝细胞疾病、胆汁淤积、混合型肝炎、黄疸、肝功能指标升高）；感染（艰难梭菌相关性腹泻）；代谢及营养（低血糖、低镁血症、低钙血症、低钾血症、低钠血症、体重增加）；肌肉骨骼系统（肌无力、肌痛、肌痉挛、关节疼痛、腿部疼痛、骨折）；神经精神系统（抑郁、激动、攻击性、幻觉、意识模糊、失眠、紧张不安、淡漠、嗜睡、焦虑、梦异常、震颤、感觉异常、眩晕、味觉障碍）；呼吸系统（鼻衄、咽痛）；皮肤和皮下组织（亚急性皮肤型红斑狼疮、中毒性表皮坏死松解症、史蒂文斯-约翰逊综合征、多形性红斑、光敏性、荨麻疹、皮疹、皮炎、瘙痒、瘀点、紫癜、脱发、皮肤干燥、多汗）；耳部（耳鸣）；眼部（视神经萎缩、前部缺血性视神经病变、视神经炎、干眼综合征、眼刺激、视物模糊、复视）；泌尿生殖系统（间质性肾炎、血尿、蛋白尿、血肌酐升高、镜下脓尿、尿路感染、糖尿、尿频、睾丸疼痛）；血液和淋巴系统（粒细胞缺乏症、溶血性贫血、全血细胞减少症、中性粒细胞减少症、贫血、血小板减少症、白细胞减少症、白细胞增多症）。',
    storage: '密封，25℃以下保存。',
    sources: [src('AstraZeneca Pty Ltd', 'http://drugs.dxy.cn/pc/drug/w1mXvJHxm2xbLCmUWzQyTA==', ['contraindications', 'adverse_reactions', 'storage'], 'PUBLIC_DATABASE')]
  },
  {
    id: 138, name: '泮托拉唑钠肠溶胶囊',
    contraindications: '1.哺乳期妇女及妊娠三个月内妇女禁用。2.对本品过敏者禁用。',
    adverseReactions: '临床应用偶有头痛、头晕、失眠、嗜睡、恶心、腹痛、腹泻和便秘、腹胀、皮疹、肌肉疼痛、髋关节、腕关节或脊柱骨折、低镁血症、艰难梭菌相关性腹泻等症状。',
    storage: '遮光、密封，在阴凉处（不超过20℃）保存。',
    sources: [src('上海爱的发制药有限公司', 'https://www.ethypharm.com.cn/wp-content/uploads/2024/12/431671-%E6%B3%AE%E6%89%98%E6%8B%89%E5%94%91%E8%AF%B4%E6%98%8E%E4%B9%A6-2022.pdf', ['contraindications', 'adverse_reactions', 'storage'])]
  },
  {
    id: 139, name: '兰索拉唑肠溶片',
    contraindications: '有药物过敏史者，肝功能障碍者及高龄者须慎用。',
    adverseReactions: '（1）过敏症：有时出现皮疹、瘙痒等，出现该症状须停药。（2）肝脏：因为有时出现GOT、GPT、AL-P、LDH、r-GTP升高现象，要注意观察，发现异常时须停药或遵医嘱。（3）血液：有时出现贫血、白血球减少、嗜酸性白血球增多、血小板减少等。（4）消化系统：有时出现便秘、腹泻、口干、腹胀等。（5）神经系统：有时出现头痛、困倦、失眠等。（6）其它：偶尔出现发烧、总胆固醇、尿酸值升高等。',
    storage: '遮光，密封，在阴凉（不超过20℃）干燥处保存。',
    sources: [src('海南全星制药有限公司', 'https://www.dgphospital.com/dgsrmyyx/ypsmscx/202210/ca9e6ffb7ee048e4bf9cf03fae48c0d2.shtml', ['contraindications', 'adverse_reactions', 'storage'], 'PUBLIC_DATABASE')]
  },
  {
    id: 145, name: '乳果糖口服溶液',
    contraindications: '对本品中任何成份过敏者。胃肠道梗阻，急腹痛及与其他导泻剂同时使用，消化道穿孔或存在消化道穿孔的风险（例如急性炎症性肠病，如溃疡性结肠炎、克罗恩病）。半乳糖或果糖不耐受、乳糖酶缺乏、半乳糖血症或葡萄糖/半乳糖吸收不良综合症患者。',
    adverseReactions: '治疗初始几天可能会有腹胀，通常继续治疗即可消失；当剂量高于推荐治疗剂量时，可能会出现腹痛和腹泻，此时应减少使用剂量。如果长期大剂量服用，患者可能会因腹泻出现电解质紊乱。治疗肝性脑病时，有报道极少数病例发生高钠血症。安慰剂对照临床试验中：十分常见（≥1/10）腹泻；常见（≥1/100且<1/10）胃肠胀气、腹痛、恶心、呕吐；偶见（≥1/1000且<1/100）腹泻导致电解质平衡紊乱；未知：超敏反应、皮疹、瘙痒、荨麻疹、红斑。',
    storage: '避光，10-25℃保存。',
    sources: [src('Abbott B.V.', 'https://www.abbott.com.cn/content/dam/corp/abbott/cn-cn/2024update/Lactulose_Oral_Solution_Dai_Rx_20220523.pdf', ['contraindications', 'adverse_reactions', 'storage'])]
  }
)

safetyRows.push(
  { id: 100, name: '阿莫西林胶囊', storage: '遮光，密封保存。', sources: [src('浙江亚峰药厂有限公司', 'https://www.yafeng.cn/amxljn/12.html', ['storage'])] },
  { id: 102, name: '阿莫西林克拉维酸钾片', storage: '密封，在凉暗（避光并不超过20℃）干燥处保存。', sources: [src('鲁南贝特制药有限公司', 'https://pre.lunan.com.cn/m/Pages/221.html', ['storage'])] },
  { id: 105, name: '头孢克肟胶囊', storage: '遮光，密封，在阴凉处（不超过20℃）保存。', sources: [src('浙江昂利康制药股份有限公司', 'http://www.alkpharm.com/product_detail_zh/typeid/3/id/14.html', ['storage'])] },
  { id: 107, name: '头孢氨苄胶囊', storage: '遮光，密封，在凉暗处（不超过20℃）保存。', sources: [src('苏州第三制药厂有限责任公司', 'http://suzhoudisanzhiyao.com/Home/kangganran/733.html', ['storage'])] },
  { id: 108, name: '头孢呋辛酯片', storage: '30℃以下保存。', sources: [src('珠海联邦制药股份有限公司中山分公司', 'http://io.ctdm.org.cn/upload/ueditor/file/20231219/1702969933366042006.pdf', ['storage'])] },
  { id: 110, name: '阿奇霉素片', storage: '密封，在干燥处保存。', sources: [src('扬子江药业集团四川海蓉药业有限公司', 'http://www.schairong.com/show-72.html', ['storage'])] },
  { id: 113, name: '克拉霉素片', storage: '遮光，密封，在阴凉（不超过20℃）干燥处保存。', sources: [src('苏州东瑞制药有限公司', 'http://www.dawnrays.com/product/img/%E5%9B%BA%E5%9E%8B%E5%89%82%E6%8A%97%E7%94%9F%E7%B4%A0/%E7%94%B2%E8%BF%AA/%E5%85%8B%E6%8B%89%E9%9C%89%E7%B4%A0%E7%89%87.pdf', ['storage'])] },
  { id: 115, name: '左氧氟沙星片', storage: '遮光，室温密闭保存。', sources: [src('第一三共制药（北京）有限公司', 'https://www.daiichisankyo.com.cn/Admin/PlugIn/Ueditor/net/upload/%E5%8F%AF%E4%B9%90%E5%BF%85%E5%A6%A5%200.5g4786283.pdf', ['storage'])] },
  { id: 116, name: '环丙沙星片', storage: '遮光，密封保存。', sources: [src('广州白云山医药集团股份有限公司白云山制药总厂', 'https://byszc.com/upfile/2018/04/20180418103453_182.pdf', ['storage'])] },
  { id: 129, name: '萘普生片', storage: '遮光，密封保存。', sources: [src('南京白敬宇制药有限责任公司', 'https://ds.rhypw.com/xt_commodity.html?code=8db42991-28f4-bbb8-4684-c4a8ddc8182a&id=5ee82233d32264ad0f998dda&level=4', ['storage'], 'PUBLIC_DATABASE')] },
  { id: 133, name: '美洛昔康片', storage: '遮光，密封保存。', sources: [src('苏州天马医药集团天吉生物制药有限公司', 'https://fmgj.cn/?content/34', ['storage'])] },
  { id: 156, name: '厄贝沙坦片', storage: '30℃以下干燥处保存。', sources: [src('赛诺菲（中国）投资有限公司', 'https://www.sanofi.cn/assets/dot-cn/pages/docs/products/prescription-products/Aprovel-cn-20260611.pdf', ['storage'])] },
  { id: 157, name: '氯沙坦钾片', storage: '遮光，密封，30℃以下干燥处保存。', sources: [src('扬子江药业集团四川海蓉药业有限公司', 'http://www.schairong.com/show-139.html', ['storage'])] },
  { id: 158, name: '酒石酸美托洛尔片', storage: '遮光，密封保存。', sources: [src('39药品通', 'https://wapypk.39.net/508392/manual/', ['storage'], 'PUBLIC_DATABASE')] },
  { id: 160, name: '阿托伐他汀钙片', storage: '密封，25℃以下干燥处保存。', sources: [src('39药品通', 'https://wapypk.39.net/551650/manual/', ['storage'], 'PUBLIC_DATABASE')] },
  { id: 161, name: '瑞舒伐他汀钙片', storage: '遮光，密封，在阴凉（不超过20℃）干燥处保存。', sources: [src('益药康德乐大药房', 'https://www.baiji.com.cn/goods-8761.html', ['storage'], 'PUBLIC_DATABASE')] },
  { id: 162, name: '辛伐他汀片', storage: '遮光，密封，阴凉处（不超过20℃）保存。', sources: [src('天方药业有限公司', 'https://www.topfond.com/product/21.html?productCateId=7', ['storage'])] },
  { id: 173, name: '布地奈德气雾剂', storage: '密闭，在阴凉处（不超过20℃）保存。', sources: [src('鲁南制药集团', 'https://www.lunan.com.cn/Product/Product/instruction/id/73.html?l=zh-CN', ['storage'])] },
  { id: 180, name: '盐酸二甲双胍片', storage: '密封保存。', sources: [src('东莞市人民医院', 'https://www.dgphospital.com/dgsrmyyx/ypsmscx/202210/12a413353aa0474abb91a2ec990961b2.shtml', ['storage'], 'PUBLIC_DATABASE')] },
  { id: 188, name: '瑞格列奈片', storage: '密封，不超过25℃保存。请储存在原密封包装中。', sources: [src('江苏恒瑞医药股份有限公司', 'http://www.santao.com.cn/index.php?m=content&c=index&a=show&catid=12&id=92', ['storage'])] },
  { id: 189, name: '吡格列酮片', storage: '常温（10～30℃）保存。', sources: [src('东莞市人民医院', 'https://www.dgphospital.com/dgsrmyyx/ypsmscx/202210/314655e4e6b5491ba72a6882b36ef354.shtml', ['storage'], 'PUBLIC_DATABASE')] }
)

function mergeSources(sources) {
  const byUrl = new Map()
  for (const source of sources) {
    const previous = byUrl.get(source.url)
    byUrl.set(source.url, previous
      ? { ...previous, fields: [...new Set([...previous.fields, ...source.fields])] }
      : source)
  }
  return [...byUrl.values()]
}

for (const safety of safetyRows) {
  if (!rows.some((row) => row.id === safety.id)) {
    rows.push({ id: safety.id, name: safety.name, sources: [] })
  }
}

for (const baseRow of rows) {
  const safety = safetyRows.find((item) => item.id === baseRow.id)
  const row = safety
    ? { ...baseRow, ...safety, storage: baseRow.storage || safety.storage, sources: mergeSources([...baseRow.sources, ...safety.sources]) }
    : baseRow
  const assignments = []
  if (row.usage) {
    assignments.push(`label_version=IF(NULLIF(TRIM(usage_dosage), '') IS NULL, '中文公开说明书', label_version)`)
  }
  for (const [field, column] of Object.entries(fieldColumns)) {
    if (!row[field]) continue
    assignments.push(`${column}=IF(NULLIF(TRIM(${column}), '') IS NULL, ${q(row[field])}, ${column})`)
  }
  lines.push(`-- ${row.id} ${row.name}`)
  lines.push(`UPDATE drug SET ${assignments.join(', ')} WHERE drug_id=${row.id};`)

  for (const source of row.sources) {
    const title = `${row.name}说明书`
    lines.push(
      `INSERT INTO knowledge_source (source_name,source_type,publisher,source_url,document_title,license_note) ` +
      `SELECT ${q(source.publisher)},${q(source.type)},${q(source.publisher)},${q(source.url)},${q(title)},` +
      `'公开资料字段转录；原始内容权利归来源方所有' WHERE NOT EXISTS ` +
      `(SELECT 1 FROM knowledge_source WHERE source_url=${q(source.url)});`
    )
    lines.push(
      `UPDATE drug_source ds JOIN knowledge_source ks ON ks.source_id=ds.source_id ` +
      `SET ds.source_item_ref=${q(source.fields.join(','))},ds.verified_status='VERIFIED',ds.verified_at=NOW() ` +
      `WHERE ds.drug_id=${row.id} AND ks.source_url=${q(source.url)};`
    )
    lines.push(
      `INSERT INTO drug_source (drug_id,source_id,source_item_ref,is_primary,verified_status,verified_at) ` +
      `SELECT ${row.id},source_id,${q(source.fields.join(','))},0,'VERIFIED',NOW() FROM knowledge_source ` +
      `WHERE source_url=${q(source.url)} AND NOT EXISTS (SELECT 1 FROM drug_source ds ` +
      `JOIN knowledge_source ks2 ON ks2.source_id=ds.source_id WHERE ds.drug_id=${row.id} AND ks2.source_url=${q(source.url)});`
    )
  }
  lines.push('')
}

lines.push('COMMIT;', '')
fs.writeFileSync(OUT, lines.join('\n'), 'utf8')
console.log(`已生成 ${rows.length} 种药品的补全 SQL：${OUT}`)
console.log('未处理：胰岛素注射液（具体制剂与个体化剂量无法安全统一）。')
console.log('英文名仍留空：复方鲜竹沥液（未获得可靠英文名称）。')
