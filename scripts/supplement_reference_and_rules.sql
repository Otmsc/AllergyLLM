-- =====================================================================
-- 参考数据补充：药品成分 / 过敏原 / 成分-过敏原审核规则
-- 整理依据：
--   1. WHO/IUIS Allergen Nomenclature（allergen.org，官方过敏原命名）
--   2. COMPARE Allergen Database（comparedatabase.org）
--   3. AllergenOnline v24（allergenonline.org，2026-01-26 更新）
--   4. Allergome（allergome.org）
--   5. Allergenia（allergenia.gzhmu.edu.cn，广州医科大学）
--   6. 中国药典 2020 年版 / NMPA 药品说明书（药品成分与类别）
-- 说明：
--   * 仅使用 INSERT IGNORE / WHERE NOT EXISTS，不修改表结构、不删除既有数据；
--   * 过敏原条目采用 WHO/IUIS 官方命名（如 Ara h 1、Der p 1、Bet v 1），
--     中文名为便于管理端检索的来源名称；
--   * 新增成分-过敏原规则一律为 PENDING（待审核），审核通过前不参与筛查；
--   * 执行：mysql -uroot -p1234 allergy_llm < scripts/supplement_reference_and_rules.sql
-- =====================================================================

USE allergy_llm;
SET NAMES utf8mb4;
START TRANSACTION;

-- ---------------------------------------------------------------------
-- 1. 登记权威来源（按 source_name 幂等）
-- ---------------------------------------------------------------------
INSERT INTO knowledge_source (source_name, source_type, publisher, source_url, document_title,
                              published_date, revision_date, retrieved_at, license_note, source_status)
SELECT 'WHO/IUIS Allergen Nomenclature', 'OFFICIAL_DATABASE',
       'WHO/IUIS Allergen Nomenclature Sub-Committee', 'https://www.allergen.org/',
       'WHO/IUIS Allergen Nomenclature Database', NULL, NULL, NOW(),
       '仅引用官方过敏原命名与分子分类信息，不复制数据库正文', 1
WHERE NOT EXISTS (SELECT 1 FROM knowledge_source WHERE source_name = 'WHO/IUIS Allergen Nomenclature');

INSERT INTO knowledge_source (source_name, source_type, publisher, source_url, document_title,
                              published_date, revision_date, retrieved_at, license_note, source_status)
SELECT 'COMPARE Allergen Database', 'PUBLIC_DATABASE',
       'Health and Environmental Sciences Institute (HESI)', 'https://comparedatabase.org/',
       'COMPARE Allergen Database', '2026-01-01', NULL, NOW(),
       '仅引用过敏原清单与分子分类信息，不复制数据库正文', 1
WHERE NOT EXISTS (SELECT 1 FROM knowledge_source WHERE source_name = 'COMPARE Allergen Database');

INSERT INTO knowledge_source (source_name, source_type, publisher, source_url, document_title,
                              published_date, revision_date, retrieved_at, license_note, source_status)
SELECT 'AllergenOnline', 'PUBLIC_DATABASE',
       'Food Allergy Research and Resource Program (FARRP), University of Nebraska-Lincoln',
       'https://www.allergenonline.org/', 'AllergenOnline Database v24', '2026-01-26', NULL, NOW(),
       '仅引用过敏原清单与分子分类信息，不复制数据库正文', 1
WHERE NOT EXISTS (SELECT 1 FROM knowledge_source WHERE source_name = 'AllergenOnline');

INSERT INTO knowledge_source (source_name, source_type, publisher, source_url, document_title,
                              published_date, revision_date, retrieved_at, license_note, source_status)
SELECT 'Allergome', 'PUBLIC_DATABASE', 'Allergy Data Laboratories', 'https://www.allergome.org/',
       'Allergome Database', NULL, NULL, NOW(),
       '仅引用过敏原条目与交叉链接信息，不复制数据库正文', 1
WHERE NOT EXISTS (SELECT 1 FROM knowledge_source WHERE source_name = 'Allergome');

INSERT INTO knowledge_source (source_name, source_type, publisher, source_url, document_title,
                              published_date, revision_date, retrieved_at, license_note, source_status)
SELECT 'Allergenia', 'PUBLIC_DATABASE', '广州医科大学过敏反应与临床免疫重点实验室',
       'https://allergenia.gzhmu.edu.cn/', 'Allergenia 过敏原蛋白数据库', NULL, NULL, NOW(),
       '仅引用经验证的过敏原条目名称，不复制数据库正文', 1
WHERE NOT EXISTS (SELECT 1 FROM knowledge_source WHERE source_name = 'Allergenia');

-- ---------------------------------------------------------------------
-- 2. 药品成分（ACTIVE 有效成分）
--    命名参考中国药典 2020 年版通用名称与 INN 英文名
-- ---------------------------------------------------------------------
INSERT IGNORE INTO ingredient (standard_name, english_name, ingredient_type, description, record_status) VALUES
('青霉素G', 'Penicillin G', 'ACTIVE', '青霉素类 β-内酰胺抗生素', 1),
('青霉素V', 'Penicillin V', 'ACTIVE', '口服青霉素类抗生素', 1),
('氨苄西林', 'Ampicillin', 'ACTIVE', '氨基青霉素类抗生素', 1),
('克拉维酸', 'Clavulanic acid', 'ACTIVE', 'β-内酰胺酶抑制剂', 1),
('哌拉西林', 'Piperacillin', 'ACTIVE', '酰脲类青霉素', 1),
('苯唑西林', 'Oxacillin', 'ACTIVE', '耐酶青霉素', 1),
('氯唑西林', 'Cloxacillin', 'ACTIVE', '耐酶青霉素', 1),
('头孢氨苄', 'Cefalexin', 'ACTIVE', '第一代头孢菌素', 1),
('头孢拉定', 'Cephradine', 'ACTIVE', '第一代头孢菌素', 1),
('头孢唑林', 'Cefazolin', 'ACTIVE', '第一代头孢菌素', 1),
('头孢呋辛', 'Cefuroxime', 'ACTIVE', '第二代头孢菌素', 1),
('头孢克洛', 'Cefaclor', 'ACTIVE', '第二代头孢菌素', 1),
('头孢丙烯', 'Cefprozil', 'ACTIVE', '第二代头孢菌素', 1),
('头孢地尼', 'Cefdinir', 'ACTIVE', '第三代头孢菌素', 1),
('头孢曲松', 'Ceftriaxone', 'ACTIVE', '第三代头孢菌素', 1),
('头孢他啶', 'Ceftazidime', 'ACTIVE', '第三代头孢菌素', 1),
('头孢吡肟', 'Cefepime', 'ACTIVE', '第四代头孢菌素', 1),
('头孢泊肟酯', 'Cefpodoxime proxetil', 'ACTIVE', '第三代头孢菌素前体药', 1),
('头孢托仑匹酯', 'Cefditoren pivoxil', 'ACTIVE', '第三代头孢菌素前体药', 1),
('美罗培南', 'Meropenem', 'ACTIVE', '碳青霉烯类抗生素', 1),
('亚胺培南', 'Imipenem', 'ACTIVE', '碳青霉烯类抗生素', 1),
('厄他培南', 'Ertapenem', 'ACTIVE', '碳青霉烯类抗生素', 1),
('氨曲南', 'Aztreonam', 'ACTIVE', '单环β-内酰胺类抗生素', 1),
('磺胺甲噁唑', 'Sulfamethoxazole', 'ACTIVE', '磺胺类抗菌药', 1),
('磺胺嘧啶', 'Sulfadiazine', 'ACTIVE', '磺胺类抗菌药', 1),
('柳氮磺吡啶', 'Sulfasalazine', 'ACTIVE', '含磺胺吡啶结构的抗炎药', 1),
('甲氧苄啶', 'Trimethoprim', 'ACTIVE', '二氢叶酸还原酶抑制剂', 1),
('诺氟沙星', 'Norfloxacin', 'ACTIVE', '氟喹诺酮类抗菌药', 1),
('左氧氟沙星', 'Levofloxacin', 'ACTIVE', '氟喹诺酮类抗菌药', 1),
('环丙沙星', 'Ciprofloxacin', 'ACTIVE', '氟喹诺酮类抗菌药', 1),
('莫西沙星', 'Moxifloxacin', 'ACTIVE', '氟喹诺酮类抗菌药', 1),
('氧氟沙星', 'Ofloxacin', 'ACTIVE', '氟喹诺酮类抗菌药', 1),
('阿奇霉素', 'Azithromycin', 'ACTIVE', '大环内酯类抗生素', 1),
('克拉霉素', 'Clarithromycin', 'ACTIVE', '大环内酯类抗生素', 1),
('红霉素', 'Erythromycin', 'ACTIVE', '大环内酯类抗生素', 1),
('罗红霉素', 'Roxithromycin', 'ACTIVE', '大环内酯类抗生素', 1),
('克林霉素', 'Clindamycin', 'ACTIVE', '林可酰胺类抗生素', 1),
('林可霉素', 'Lincomycin', 'ACTIVE', '林可酰胺类抗生素', 1),
('多西环素', 'Doxycycline', 'ACTIVE', '四环素类抗生素', 1),
('四环素', 'Tetracycline', 'ACTIVE', '四环素类抗生素', 1),
('米诺环素', 'Minocycline', 'ACTIVE', '四环素类抗生素', 1),
('万古霉素', 'Vancomycin', 'ACTIVE', '糖肽类抗生素', 1),
('替考拉宁', 'Teicoplanin', 'ACTIVE', '糖肽类抗生素', 1),
('利奈唑胺', 'Linezolid', 'ACTIVE', '噁唑烷酮类抗菌药', 1),
('甲硝唑', 'Metronidazole', 'ACTIVE', '硝基咪唑类抗菌药', 1),
('替硝唑', 'Tinidazole', 'ACTIVE', '硝基咪唑类抗菌药', 1),
('呋喃妥因', 'Nitrofurantoin', 'ACTIVE', '硝基呋喃类抗菌药', 1),
('异烟肼', 'Isoniazid', 'ACTIVE', '抗结核一线药物', 1),
('利福平', 'Rifampicin', 'ACTIVE', '抗结核一线药物', 1),
('吡嗪酰胺', 'Pyrazinamide', 'ACTIVE', '抗结核一线药物', 1),
('乙胺丁醇', 'Ethambutol', 'ACTIVE', '抗结核一线药物', 1),
('氟康唑', 'Fluconazole', 'ACTIVE', '三唑类抗真菌药', 1),
('伊曲康唑', 'Itraconazole', 'ACTIVE', '三唑类抗真菌药', 1),
('伏立康唑', 'Voriconazole', 'ACTIVE', '三唑类抗真菌药', 1),
('两性霉素B', 'Amphotericin B', 'ACTIVE', '多烯类抗真菌药', 1),
('阿昔洛韦', 'Aciclovir', 'ACTIVE', '抗疱疹病毒药', 1),
('伐昔洛韦', 'Valaciclovir', 'ACTIVE', '抗疱疹病毒药', 1),
('奥司他韦', 'Oseltamivir', 'ACTIVE', '抗流感病毒药', 1),
('对乙酰氨基酚', 'Paracetamol', 'ACTIVE', '解热镇痛药', 1),
('阿司匹林', 'Aspirin', 'ACTIVE', '水杨酸类解热镇痛抗炎药', 1),
('双氯芬酸', 'Diclofenac', 'ACTIVE', '非甾体抗炎药', 1),
('塞来昔布', 'Celecoxib', 'ACTIVE', '选择性COX-2抑制剂', 1),
('美洛昔康', 'Meloxicam', 'ACTIVE', '非甾体抗炎药', 1),
('尼美舒利', 'Nimesulide', 'ACTIVE', '非甾体抗炎药', 1),
('吲哚美辛', 'Indometacin', 'ACTIVE', '非甾体抗炎药', 1),
('萘普生', 'Naproxen', 'ACTIVE', '非甾体抗炎药', 1),
('酮洛芬', 'Ketoprofen', 'ACTIVE', '非甾体抗炎药', 1),
('洛索洛芬', 'Loxoprofen', 'ACTIVE', '非甾体抗炎药前体药', 1),
('氯诺昔康', 'Lornoxicam', 'ACTIVE', '非甾体抗炎药', 1),
('氨基比林', 'Aminophenazone', 'ACTIVE', '吡唑酮类解热镇痛药', 1),
('咖啡因', 'Caffeine', 'ACTIVE', '中枢兴奋药', 1),
('苯巴比妥', 'Phenobarbital', 'ACTIVE', '巴比妥类抗癫痫药', 1),
('卡马西平', 'Carbamazepine', 'ACTIVE', '芳香族抗癫痫药', 1),
('苯妥英钠', 'Phenytoin sodium', 'ACTIVE', '芳香族抗癫痫药', 1),
('丙戊酸', 'Valproic acid', 'ACTIVE', '广谱抗癫痫药', 1),
('拉莫三嗪', 'Lamotrigine', 'ACTIVE', '芳香族抗癫痫药', 1),
('奥卡西平', 'Oxcarbazepine', 'ACTIVE', '芳香族抗癫痫药', 1),
('左乙拉西坦', 'Levetiracetam', 'ACTIVE', '抗癫痫药', 1),
('阿普唑仑', 'Alprazolam', 'ACTIVE', '苯二氮䓬类镇静催眠药', 1),
('地西泮', 'Diazepam', 'ACTIVE', '苯二氮䓬类镇静催眠药', 1),
('氯硝西泮', 'Clonazepam', 'ACTIVE', '苯二氮䓬类抗癫痫药', 1),
('艾司唑仑', 'Estazolam', 'ACTIVE', '苯二氮䓬类镇静催眠药', 1),
('佐匹克隆', 'Zopiclone', 'ACTIVE', '非苯二氮䓬类镇静催眠药', 1),
('曲马多', 'Tramadol', 'ACTIVE', '阿片类镇痛药', 1),
('吗啡', 'Morphine', 'ACTIVE', '阿片类镇痛药', 1),
('芬太尼', 'Fentanyl', 'ACTIVE', '阿片类镇痛药', 1),
('利多卡因', 'Lidocaine', 'ACTIVE', '酰胺类局部麻醉药', 1),
('布比卡因', 'Bupivacaine', 'ACTIVE', '酰胺类局部麻醉药', 1),
('罗哌卡因', 'Ropivacaine', 'ACTIVE', '酰胺类局部麻醉药', 1),
('普鲁卡因', 'Procaine', 'ACTIVE', '酯类局部麻醉药', 1),
('肾上腺素', 'Adrenaline', 'ACTIVE', '拟肾上腺素药', 1),
('去甲肾上腺素', 'Noradrenaline', 'ACTIVE', '拟肾上腺素药', 1),
('多巴胺', 'Dopamine', 'ACTIVE', '拟肾上腺素药', 1),
('胺碘酮', 'Amiodarone', 'ACTIVE', 'Ⅲ类抗心律失常药', 1),
('普罗帕酮', 'Propafenone', 'ACTIVE', 'Ⅰc类抗心律失常药', 1),
('美托洛尔', 'Metoprolol', 'ACTIVE', 'β受体阻滞剂', 1),
('普萘洛尔', 'Propranolol', 'ACTIVE', 'β受体阻滞剂', 1),
('氨氯地平', 'Amlodipine', 'ACTIVE', '二氢吡啶类钙通道阻滞剂', 1),
('硝苯地平', 'Nifedipine', 'ACTIVE', '二氢吡啶类钙通道阻滞剂', 1),
('缬沙坦', 'Valsartan', 'ACTIVE', '血管紧张素Ⅱ受体拮抗剂', 1),
('氯沙坦', 'Losartan', 'ACTIVE', '血管紧张素Ⅱ受体拮抗剂', 1),
('卡托普利', 'Captopril', 'ACTIVE', '血管紧张素转换酶抑制剂', 1),
('依那普利', 'Enalapril', 'ACTIVE', '血管紧张素转换酶抑制剂', 1),
('培哚普利', 'Perindopril', 'ACTIVE', '血管紧张素转换酶抑制剂', 1),
('氢氯噻嗪', 'Hydrochlorothiazide', 'ACTIVE', '噻嗪类利尿药', 1),
('呋塞米', 'Furosemide', 'ACTIVE', '袢利尿药', 1),
('螺内酯', 'Spironolactone', 'ACTIVE', '保钾利尿药', 1),
('阿托伐他汀', 'Atorvastatin', 'ACTIVE', '他汀类调脂药', 1),
('瑞舒伐他汀', 'Rosuvastatin', 'ACTIVE', '他汀类调脂药', 1),
('辛伐他汀', 'Simvastatin', 'ACTIVE', '他汀类调脂药', 1),
('二甲双胍', 'Metformin', 'ACTIVE', '双胍类降糖药', 1),
('格列本脲', 'Glibenclamide', 'ACTIVE', '磺脲类降糖药', 1),
('格列美脲', 'Glimepiride', 'ACTIVE', '磺脲类降糖药', 1),
('阿卡波糖', 'Acarbose', 'ACTIVE', 'α-葡萄糖苷酶抑制剂', 1),
('胰岛素', 'Insulin', 'ACTIVE', '多肽类降糖药', 1),
('左甲状腺素', 'Levothyroxine', 'ACTIVE', '甲状腺激素类药', 1),
('甲巯咪唑', 'Thiamazole', 'ACTIVE', '抗甲状腺药', 1),
('丙硫氧嘧啶', 'Propylthiouracil', 'ACTIVE', '抗甲状腺药', 1),
('泼尼松', 'Prednisone', 'ACTIVE', '糖皮质激素', 1),
('地塞米松', 'Dexamethasone', 'ACTIVE', '糖皮质激素', 1),
('甲泼尼龙', 'Methylprednisolone', 'ACTIVE', '糖皮质激素', 1),
('氢化可的松', 'Hydrocortisone', 'ACTIVE', '糖皮质激素', 1),
('氯苯那敏', 'Chlorphenamine', 'ACTIVE', '第一代抗组胺药', 1),
('氯雷他定', 'Loratadine', 'ACTIVE', '第二代抗组胺药', 1),
('西替利嗪', 'Cetirizine', 'ACTIVE', '第二代抗组胺药', 1),
('依巴斯汀', 'Ebastine', 'ACTIVE', '第二代抗组胺药', 1),
('孟鲁司特', 'Montelukast', 'ACTIVE', '白三烯受体拮抗剂', 1),
('沙丁胺醇', 'Salbutamol', 'ACTIVE', '短效β2受体激动剂', 1),
('氨茶碱', 'Aminophylline', 'ACTIVE', '茶碱类支气管扩张药', 1),
('多潘立酮', 'Domperidone', 'ACTIVE', '促胃肠动力药', 1),
('奥美拉唑', 'Omeprazole', 'ACTIVE', '质子泵抑制剂', 1),
('兰索拉唑', 'Lansoprazole', 'ACTIVE', '质子泵抑制剂', 1),
('雷贝拉唑', 'Rabeprazole', 'ACTIVE', '质子泵抑制剂', 1),
('铝碳酸镁', 'Hydrotalcite', 'ACTIVE', '抗酸药', 1),
('蒙脱石', 'Diosmectite', 'ACTIVE', '止泻药', 1),
('莫沙必利', 'Mosapride', 'ACTIVE', '促胃肠动力药', 1),
('甲氧氯普胺', 'Metoclopramide', 'ACTIVE', '促胃肠动力药', 1),
('昂丹司琼', 'Ondansetron', 'ACTIVE', '5-HT3受体拮抗剂', 1),
('碘海醇', 'Iohexol', 'ACTIVE', '非离子型碘造影剂', 1),
('碘克沙醇', 'Iodixanol', 'ACTIVE', '非离子型二聚体碘造影剂', 1),
('钆喷酸葡胺', 'Gadopentetate dimeglumine', 'ACTIVE', '钆类磁共振造影剂', 1),
('肝素', 'Heparin', 'ACTIVE', '抗凝血药', 1),
('华法林', 'Warfarin', 'ACTIVE', '香豆素类抗凝血药', 1),
('氯吡格雷', 'Clopidogrel', 'ACTIVE', '抗血小板药', 1),
('别嘌醇', 'Allopurinol', 'ACTIVE', '黄嘌呤氧化酶抑制剂', 1),
('维生素C', 'Ascorbic acid', 'ACTIVE', '水溶性维生素', 1),
('维生素B1', 'Thiamine', 'ACTIVE', '水溶性维生素', 1),
('叶酸', 'Folic acid', 'ACTIVE', '水溶性维生素', 1),
('甲钴胺', 'Mecobalamin', 'ACTIVE', '维生素B12衍生物', 1),
('硫酸亚铁', 'Ferrous sulfate', 'ACTIVE', '铁剂', 1),
('碳酸钙', 'Calcium carbonate', 'ACTIVE', '钙剂', 1),
('氯化钾', 'Potassium chloride', 'ACTIVE', '电解质补充药', 1),
('葡萄糖', 'Glucose', 'ACTIVE', '碳水化合物类输液成分', 1),
('氯化钠', 'Sodium chloride', 'ACTIVE', '电解质类输液成分', 1),
('泛影葡胺', 'Diatrizoate meglumine', 'ACTIVE', '离子型碘造影剂', 1);

-- ---------------------------------------------------------------------
-- 3. 药品成分（EXCIPIENT 辅料）
-- ---------------------------------------------------------------------
INSERT IGNORE INTO ingredient (standard_name, english_name, ingredient_type, description, record_status) VALUES
('微晶纤维素', 'Microcrystalline cellulose', 'EXCIPIENT', '片剂填充剂与崩解剂', 1),
('羟丙甲纤维素', 'Hypromellose', 'EXCIPIENT', '包衣材料与黏合剂', 1),
('羧甲淀粉钠', 'Sodium starch glycolate', 'EXCIPIENT', '崩解剂', 1),
('交联聚维酮', 'Crospovidone', 'EXCIPIENT', '崩解剂', 1),
('聚维酮K30', 'Povidone K30', 'EXCIPIENT', '黏合剂', 1),
('硬脂酸镁', 'Magnesium stearate', 'EXCIPIENT', '润滑剂', 1),
('滑石粉', 'Talc', 'EXCIPIENT', '助流剂', 1),
('二氧化硅', 'Silicon dioxide', 'EXCIPIENT', '助流剂', 1),
('蔗糖', 'Sucrose', 'EXCIPIENT', '甜味剂与稀释剂', 1),
('甘露醇', 'Mannitol', 'EXCIPIENT', '填充剂与冻干保护剂', 1),
('山梨醇', 'Sorbitol', 'EXCIPIENT', '甜味剂与保湿剂', 1),
('明胶', 'Gelatin', 'EXCIPIENT', '胶囊壳与黏合剂', 1),
('大豆油', 'Soybean oil', 'EXCIPIENT', '注射用油与溶剂', 1),
('卵磷脂', 'Lecithin', 'EXCIPIENT', '乳化剂', 1),
('花生油', 'Arachis oil', 'EXCIPIENT', '油性溶剂', 1),
('乙醇', 'Ethanol', 'EXCIPIENT', '溶剂', 1),
('丙二醇', 'Propylene glycol', 'EXCIPIENT', '溶剂与保湿剂', 1),
('甘油', 'Glycerol', 'EXCIPIENT', '溶剂与保湿剂', 1),
('聚乙二醇400', 'Polyethylene glycol 400', 'EXCIPIENT', '溶剂与增塑剂', 1),
('聚山梨酯80', 'Polysorbate 80', 'EXCIPIENT', '增溶剂与乳化剂', 1),
('苯甲醇', 'Benzyl alcohol', 'EXCIPIENT', '抑菌剂', 1),
('亚硫酸钠', 'Sodium sulfite', 'EXCIPIENT', '抗氧剂', 1),
('焦亚硫酸钠', 'Sodium metabisulfite', 'EXCIPIENT', '抗氧剂', 1),
('苯甲酸钠', 'Sodium benzoate', 'EXCIPIENT', '防腐剂', 1),
('柠檬酸', 'Citric acid', 'EXCIPIENT', 'pH调节剂', 1),
('柠檬黄', 'Tartrazine', 'EXCIPIENT', '合成着色剂', 1),
('胭脂红', 'Carmine', 'EXCIPIENT', '合成着色剂', 1),
('日落黄', 'Sunset yellow FCF', 'EXCIPIENT', '合成着色剂', 1),
('阿斯巴甜', 'Aspartame', 'EXCIPIENT', '甜味剂', 1),
('三氯蔗糖', 'Sucralose', 'EXCIPIENT', '甜味剂', 1),
('糖精钠', 'Saccharin sodium', 'EXCIPIENT', '甜味剂', 1),
('薄荷脑', 'Menthol', 'EXCIPIENT', '矫味剂', 1),
('樟脑', 'Camphor', 'EXCIPIENT', '矫味剂与局部刺激剂', 1),
('磷酸氢钙', 'Calcium hydrogen phosphate', 'EXCIPIENT', '填充剂', 1),
('碳酸氢钠', 'Sodium bicarbonate', 'EXCIPIENT', 'pH调节剂与崩解剂', 1),
('十二烷基硫酸钠', 'Sodium lauryl sulfate', 'EXCIPIENT', '增溶剂', 1),
('卡波姆', 'Carbomer', 'EXCIPIENT', '凝胶基质', 1),
('泊洛沙姆188', 'Poloxamer 188', 'EXCIPIENT', '乳化剂与增溶剂', 1),
('二甲基硅油', 'Dimethicone', 'EXCIPIENT', '消泡剂', 1),
('矿物油', 'Mineral oil', 'EXCIPIENT', '油性基质', 1),
('羊毛脂', 'Lanolin', 'EXCIPIENT', '软膏基质', 1),
('蜂蜡', 'Beeswax', 'EXCIPIENT', '软膏基质', 1),
('氢化植物油', 'Hydrogenated vegetable oil', 'EXCIPIENT', '油性基质', 1);

-- ---------------------------------------------------------------------
-- 4. 过敏原（FOOD 食物）
-- ---------------------------------------------------------------------
INSERT IGNORE INTO allergen (standard_name, category_code, description, risk_note, record_status) VALUES
('花生', 'FOOD', 'WHO/IUIS 命名：Ara h 1（7S球蛋白）、Ara h 2（2S清蛋白）、Ara h 3（11S球蛋白）、Ara h 6、Ara h 8（PR-10）、Ara h 9（脂质转运蛋白）', 'Ara h 2 与 Ara h 6 为主要致敏组分，可致严重过敏反应', 1),
('牛奶', 'FOOD', 'WHO/IUIS 命名：Bos d 4（α-乳白蛋白）、Bos d 5（β-乳球蛋白）、Bos d 6（牛血清白蛋白）、Bos d 8（酪蛋白）', '牛奶蛋白过敏与乳糖不耐受机制不同，需区分', 1),
('鸡蛋', 'FOOD', 'WHO/IUIS 命名：Gal d 1（卵类黏蛋白）、Gal d 2（卵白蛋白）、Gal d 3（卵转铁蛋白）、Gal d 4（溶菌酶）', '卵类黏蛋白耐热，熟蛋仍可能致敏', 1),
('小麦', 'FOOD', 'WHO/IUIS 命名：Tri a 19（ω-5醇溶蛋白）、Tri a 14（脂质转运蛋白）、Tri a 12（抑制蛋白）等', '小麦依赖运动诱发过敏反应常与 Tri a 19 相关', 1),
('大豆', 'FOOD', 'WHO/IUIS 命名：Gly m 4（PR-10）、Gly m 5（β-伴大豆球蛋白）、Gly m 6（大豆球蛋白）、Gly m 8（2S清蛋白）', '大豆与桦树花粉存在 PR-10 交叉反应', 1),
('虾', 'FOOD', '甲壳类主要过敏原为原肌球蛋白：Pen a 1、Pen m 1、Met e 1 等', '与蟹、龙虾等甲壳类高度交叉反应', 1),
('蟹', 'FOOD', '蟹类主要过敏原为原肌球蛋白（tropomyosin）', '与虾类存在交叉反应', 1),
('龙虾', 'FOOD', 'WHO/IUIS 命名：Hom a 1（原肌球蛋白）', '与虾、蟹存在交叉反应', 1),
('扇贝', 'FOOD', '贝类主要过敏原包括原肌球蛋白与精氨酸激酶', '软体动物与甲壳类可能交叉反应', 1),
('牡蛎', 'FOOD', '贝类主要过敏原包括原肌球蛋白与精氨酸激酶', '软体动物与甲壳类可能交叉反应', 1),
('鱿鱼', 'FOOD', '头足类主要过敏原为原肌球蛋白', '与贝类、甲壳类可能交叉反应', 1),
('鳕鱼', 'FOOD', 'WHO/IUIS 命名：Gad m 1、Gad c 1（小清蛋白/parvalbumin）', '鱼类小清蛋白耐热，熟鱼仍可能致敏', 1),
('三文鱼', 'FOOD', 'WHO/IUIS 命名：Sal s 1（小清蛋白）', '与鳕鱼等鱼类存在交叉反应', 1),
('金枪鱼', 'FOOD', 'WHO/IUIS 命名：Thu a 1（小清蛋白）', '与鳕鱼等鱼类存在交叉反应', 1),
('鲤鱼', 'FOOD', 'WHO/IUIS 命名：Cyp c 1（小清蛋白）', '与鳕鱼等鱼类存在交叉反应', 1),
('核桃', 'FOOD', 'WHO/IUIS 命名：Jug r 1（2S清蛋白）、Jug r 2（7S球蛋白）、Jug r 3（脂质转运蛋白）', '树坚果之间可能存在交叉反应', 1),
('腰果', 'FOOD', 'WHO/IUIS 命名：Ana o 1（7S球蛋白）、Ana o 2（11S球蛋白）、Ana o 3（2S清蛋白）', '与开心果交叉反应较常见', 1),
('榛子', 'FOOD', 'WHO/IUIS 命名：Cor a 1（PR-10）、Cor a 8（脂质转运蛋白）、Cor a 9（11S球蛋白）、Cor a 14（2S清蛋白）', 'Cor a 1 与桦树花粉 Bet v 1 交叉反应', 1),
('杏仁', 'FOOD', 'WHO/IUIS 命名：Pru du 3（脂质转运蛋白）、Pru du 4（抑制蛋白）、Pru du 6（11S球蛋白）', '与桃、樱桃等蔷薇科果实可能交叉反应', 1),
('开心果', 'FOOD', 'WHO/IUIS 命名：Pis v 1（2S清蛋白）、Pis v 2（11S球蛋白）、Pis v 3（7S球蛋白）', '与腰果交叉反应较常见', 1),
('山核桃', 'FOOD', 'WHO/IUIS 命名：Car i 1（2S清蛋白）、Car i 2（7S球蛋白）、Car i 4（11S球蛋白）', '与核桃等树坚果可能交叉反应', 1),
('巴西坚果', 'FOOD', 'WHO/IUIS 命名：Ber e 1（2S清蛋白）、Ber e 2（11S球蛋白）', 'Ber e 1 为强致敏蛋白', 1),
('夏威夷果', 'FOOD', 'WHO/IUIS 命名：Mac i 1（7S球蛋白）', '树坚果过敏者需个体化评估', 1),
('芝麻', 'FOOD', 'WHO/IUIS 命名：Ses i 1～Ses i 7（2S清蛋白、7S球蛋白、油体蛋白等）', '芝麻为常见食物过敏原，可致严重反应', 1),
('荞麦', 'FOOD', 'WHO/IUIS 命名：Fag e 1（11S球蛋白）、Fag e 2（2S清蛋白）、Fag e 3（7S球蛋白）', '荞麦过敏可致严重过敏反应', 1),
('芹菜', 'FOOD', 'WHO/IUIS 命名：Api g 1（PR-10）、Api g 2（脂质转运蛋白）、Api g 4（抑制蛋白）、Api g 5', '与桦树花粉、胡萝卜存在交叉反应', 1),
('胡萝卜', 'FOOD', 'WHO/IUIS 命名：Dau c 1（PR-10）、Dau c 4（抑制蛋白）', '与芹菜、桦树花粉存在交叉反应', 1),
('苹果', 'FOOD', 'WHO/IUIS 命名：Mal d 1（PR-10）、Mal d 2（类甜蛋白）、Mal d 3（脂质转运蛋白）、Mal d 4（抑制蛋白）', 'Mal d 1 与桦树花粉 Bet v 1 交叉反应', 1),
('桃子', 'FOOD', 'WHO/IUIS 命名：Pru p 1（PR-10）、Pru p 3（脂质转运蛋白）、Pru p 4（抑制蛋白）', 'Pru p 3 为蔷薇科果实主要致敏蛋白', 1),
('樱桃', 'FOOD', 'WHO/IUIS 命名：Pru av 1（PR-10）、Pru av 2（类甜蛋白）、Pru av 3（脂质转运蛋白）、Pru av 4（抑制蛋白）', '与桃、苹果等蔷薇科果实可能交叉反应', 1),
('梨', 'FOOD', 'WHO/IUIS 命名：Pyr c 1（PR-10）、Pyr c 3（脂质转运蛋白）、Pyr c 4（抑制蛋白）', '与苹果、桃等蔷薇科果实可能交叉反应', 1),
('草莓', 'FOOD', 'WHO/IUIS 命名：Fra a 1（PR-10）、Fra a 3（脂质转运蛋白）', '草莓过敏相对少见但可致口腔过敏综合征', 1),
('猕猴桃', 'FOOD', 'WHO/IUIS 命名：Act d 1（半胱氨酸蛋白酶）、Act d 2（类甜蛋白）、Act d 8（PR-10）、Act d 11', 'Act d 1 可致严重过敏反应', 1),
('香蕉', 'FOOD', 'WHO/IUIS 命名：Mus a 1（抑制蛋白）、Mus a 2（几丁质酶）、Mus a 3（脂质转运蛋白）、Mus a 4（类甜蛋白）', '与乳胶存在交叉反应（乳胶-水果综合征）', 1),
('芒果', 'FOOD', 'WHO/IUIS 命名：Man i 1、Man i 2', '芒果皮与果肉均可致接触性或全身过敏', 1),
('番茄', 'FOOD', 'WHO/IUIS 命名：Sola l 1（多聚半乳糖醛酸酶）、Sola l 3（脂质转运蛋白）、Sola l 4（PR-10）', '与马铃薯等茄科植物可能交叉反应', 1),
('马铃薯', 'FOOD', 'WHO/IUIS 命名：Sola t 1（patatin）、Sola t 2（蛋白酶抑制剂）、Sola t 3、Sola t 4', '生马铃薯致敏性高于熟马铃薯', 1),
('甜椒', 'FOOD', 'WHO/IUIS 命名：Cap a 1、Cap a 2（抑制蛋白）', '与番茄等茄科植物可能交叉反应', 1),
('芥末', 'FOOD', 'WHO/IUIS 命名：Sin a 1（2S清蛋白）、Sin a 2（11S球蛋白）、Sin a 3（脂质转运蛋白）、Sin a 4（抑制蛋白）', '芥末为强致敏食物，可致严重反应', 1),
('羽扇豆', 'FOOD', 'WHO/IUIS 命名：Lup an 1（β-伴球蛋白）等', '与花生等豆科植物可能交叉反应', 1),
('豌豆', 'FOOD', 'WHO/IUIS 命名：Pis s 1（7S球蛋白）、Pis s 2（11S球蛋白）', '与花生、大豆等豆科植物可能交叉反应', 1),
('葵花籽', 'FOOD', 'WHO/IUIS 命名：Hel a 1、Hel a 2（抑制蛋白）、Hel a 3（脂质转运蛋白）', '葵花籽过敏可致严重反应', 1),
('大麦', 'FOOD', 'WHO/IUIS 命名：Hor v 12、Hor v 15、Hor v 20 等', '含麸质相关蛋白，乳糜泻与小麦过敏机制不同', 1),
('黑麦', 'FOOD', 'WHO/IUIS 命名：Sec c 1、Sec c 20 等', '含麸质相关蛋白，乳糜泻与小麦过敏机制不同', 1),
('玉米', 'FOOD', 'WHO/IUIS 命名：Zea m 14（脂质转运蛋白）等', '玉米过敏相对少见，可致口腔过敏综合征', 1),
('红肉（α-Gal）', 'FOOD', '半乳糖-α-1,3-半乳糖（α-Gal）表位；与蜱叮咬致敏相关', '可致进食红肉后延迟性过敏反应', 1),
('明胶', 'FOOD', '动物胶原来源蛋白；可经IgE介导致敏', '部分明胶过敏与α-Gal相关', 1),
('鲍鱼', 'FOOD', '鲍鱼主要过敏原包括原肌球蛋白与副肌球蛋白', '软体动物之间可能交叉反应', 1);

-- ---------------------------------------------------------------------
-- 5. 过敏原（OTHER 吸入/接触/生物来源）
-- ---------------------------------------------------------------------
INSERT IGNORE INTO allergen (standard_name, category_code, description, risk_note, record_status) VALUES
('屋尘螨', 'OTHER', 'WHO/IUIS 命名：Der p 1（半胱氨酸蛋白酶）、Der p 2、Der p 5、Der p 7、Der p 10（原肌球蛋白）、Der p 23', '尘螨为常见吸入性过敏原，可诱发鼻炎与哮喘', 1),
('粉尘螨', 'OTHER', 'WHO/IUIS 命名：Der f 1、Der f 2、Der f 7、Der f 10 等', '与屋尘螨存在交叉反应', 1),
('猫', 'OTHER', 'WHO/IUIS 命名：Fel d 1（子宫球蛋白）、Fel d 2（白蛋白）、Fel d 4（脂质运载蛋白）、Fel d 7', '猫皮屑过敏原可长时间悬浮于室内空气', 1),
('狗', 'OTHER', 'WHO/IUIS 命名：Can f 1、Can f 2、Can f 3（白蛋白）、Can f 4、Can f 5、Can f 6', '狗过敏原主要来自皮屑、唾液与尿液', 1),
('马', 'OTHER', 'WHO/IUIS 命名：Equ c 1（脂质运载蛋白）、Equ c 3（白蛋白）、Equ c 4', '马皮屑与毛发可致吸入性过敏', 1),
('牛毛/牛上皮', 'OTHER', 'WHO/IUIS 命名：Bos d 2（脂质运载蛋白）等', '牛上皮过敏与牛奶蛋白过敏需区分', 1),
('德国小蠊', 'OTHER', 'WHO/IUIS 命名：Bla g 1、Bla g 2、Bla g 4、Bla g 5、Bla g 6、Bla g 7（原肌球蛋白）', '蟑螂为室内常见吸入性过敏原', 1),
('美洲大蠊', 'OTHER', 'WHO/IUIS 命名：Per a 1、Per a 3、Per a 7（原肌球蛋白）', '与德国小蠊存在交叉反应', 1),
('桦树花粉', 'OTHER', 'WHO/IUIS 命名：Bet v 1（PR-10）、Bet v 2（抑制蛋白）、Bet v 4、Bet v 6、Bet v 7', 'Bet v 1 与多种果蔬 PR-10 交叉反应', 1),
('榛树花粉', 'OTHER', 'WHO/IUIS 命名：Cor a 1（PR-10）等', '与桦树花粉存在交叉反应', 1),
('桤木花粉', 'OTHER', 'WHO/IUIS 命名：Aln g 1（PR-10）、Aln g 4 等', '与桦树花粉存在交叉反应', 1),
('橡树花粉', 'OTHER', 'WHO/IUIS 命名：Que a 1（PR-10）等', '春季树花粉过敏原之一', 1),
('柏树花粉', 'OTHER', 'WHO/IUIS 命名：Cup a 1、Cup s 1 等', '冬季至春季花粉过敏原之一', 1),
('豚草花粉', 'OTHER', 'WHO/IUIS 命名：Amb a 1（果胶裂解酶）、Amb a 4、Amb a 6、Amb a 8（抑制蛋白）', '秋季杂草花粉主要过敏原', 1),
('蒿草花粉', 'OTHER', 'WHO/IUIS 命名：Art v 1、Art v 3（脂质转运蛋白）、Art v 4（抑制蛋白）、Art v 6', '与芹菜、胡萝卜等存在交叉反应', 1),
('梯牧草花粉', 'OTHER', 'WHO/IUIS 命名：Phl p 1、Phl p 2、Phl p 4、Phl p 5、Phl p 6、Phl p 7、Phl p 11、Phl p 12、Phl p 13', '禾本科花粉为常见季节性过敏原', 1),
('黑麦草花粉', 'OTHER', 'WHO/IUIS 命名：Lol p 1、Lol p 5 等', '与梯牧草花粉存在交叉反应', 1),
('鸭茅花粉', 'OTHER', 'WHO/IUIS 命名：Dac g 1、Dac g 5 等', '与梯牧草花粉存在交叉反应', 1),
('橄榄花粉', 'OTHER', 'WHO/IUIS 命名：Ole e 1、Ole e 6、Ole e 7、Ole e 9', '地中海地区常见花粉过敏原', 1),
('白蜡树花粉', 'OTHER', 'WHO/IUIS 命名：Fra e 1 等', '与桦树花粉存在交叉反应', 1),
('日本柳杉花粉', 'OTHER', 'WHO/IUIS 命名：Cry j 1、Cry j 2', '日本春季花粉症主要过敏原', 1),
('链格孢霉', 'OTHER', 'WHO/IUIS 命名：Alt a 1、Alt a 6、Alt a 8、Alt a 10、Alt a 12、Alt a 13', '霉菌为室内外常见吸入性过敏原', 1),
('烟曲霉', 'OTHER', 'WHO/IUIS 命名：Asp f 1、Asp f 2、Asp f 3、Asp f 4、Asp f 6', '烟曲霉可致过敏性支气管肺曲霉病', 1),
('青霉', 'OTHER', 'WHO/IUIS 命名：Pen ch 13、Pen ch 18、Pen ch 20 等', '常见室内霉菌过敏原', 1),
('分支孢霉', 'OTHER', 'WHO/IUIS 命名：Cla h 1、Cla h 5、Cla h 6、Cla h 8、Cla h 9、Cla h 12 等', '常见室内外霉菌过敏原', 1),
('马拉色菌', 'OTHER', 'WHO/IUIS 命名：Mala f 2、Mala f 3、Mala s 1 等', '与特应性皮炎相关', 1),
('天然橡胶乳胶', 'OTHER', 'WHO/IUIS 命名：Hev b 1、Hev b 2、Hev b 3、Hev b 5、Hev b 6、Hev b 8、Hev b 10、Hev b 11、Hev b 13', '乳胶过敏可与香蕉、猕猴桃等水果交叉反应', 1),
('豚鼠', 'OTHER', '豚鼠皮屑与毛发蛋白可致吸入性过敏', '实验室与宠物饲养人群需注意', 1),
('兔', 'OTHER', '兔皮屑与毛发蛋白可致吸入性过敏', '实验室与宠物饲养人群需注意', 1),
('鹦鹉羽毛', 'OTHER', '鸟类羽毛与羽屑蛋白可致过敏性鼻炎与哮喘', '鸟羽过敏原可悬浮于室内空气', 1),
('鸽子羽毛', 'OTHER', '鸟类羽毛与羽屑蛋白可致过敏性鼻炎与哮喘', '鸽饲养者需注意', 1),
('鸭羽毛', 'OTHER', '鸟类羽毛与羽屑蛋白可致过敏性鼻炎与哮喘', '羽绒制品可能残留羽屑蛋白', 1);

-- ---------------------------------------------------------------------
-- 6. 过敏原（DRUG 药物及药用辅料）
-- ---------------------------------------------------------------------
INSERT IGNORE INTO allergen (standard_name, category_code, description, risk_note, record_status) VALUES
('碳青霉烯类', 'DRUG', 'β-内酰胺类抗生素过敏原类别，代表药物为美罗培南、亚胺培南、厄他培南', '青霉素严重过敏者使用前需评估交叉反应风险', 1),
('单环β-内酰胺类', 'DRUG', '以氨曲南为代表的单环β-内酰胺类抗生素', '与青霉素类交叉反应率低，但与头孢他啶共享侧链', 1),
('喹诺酮类', 'DRUG', '氟喹诺酮类抗菌药过敏原类别', '可致皮疹、光敏及罕见过敏性休克', 1),
('大环内酯类', 'DRUG', '大环内酯类抗生素过敏原类别', '与红霉素等存在类内交叉反应', 1),
('氨基糖苷类', 'DRUG', '氨基糖苷类抗生素过敏原类别', '可致皮疹、嗜酸性粒细胞增多等超敏反应', 1),
('四环素类', 'DRUG', '四环素类抗生素过敏原类别', '可致光敏性皮炎及罕见全身过敏反应', 1),
('林可酰胺类', 'DRUG', '以克林霉素、林可霉素为代表的抗生素类别', '与林可霉素存在类内交叉反应', 1),
('糖肽类', 'DRUG', '以万古霉素、替考拉宁为代表的糖肽类抗生素', '万古霉素可致红人综合征及IgE介导过敏', 1),
('硝基咪唑类', 'DRUG', '以甲硝唑、替硝唑为代表的抗菌药类别', '可致皮疹、荨麻疹等过敏反应', 1),
('抗结核药物', 'DRUG', '异烟肼、利福平、吡嗪酰胺、乙胺丁醇等抗结核药类别', '可致药疹、药物性肝损伤等，需结合用药史判断', 1),
('非甾体抗炎药', 'DRUG', 'NSAIDs 类药物过敏原类别，包括布洛芬、双氯芬酸、阿司匹林等', '可诱发哮喘、荨麻疹及血管性水肿', 1),
('阿司匹林', 'DRUG', '水杨酸类解热镇痛抗炎药', '阿司匹林可致哮喘-鼻息肉综合征及严重过敏反应', 1),
('对乙酰氨基酚', 'DRUG', '解热镇痛药', '罕见但可致严重皮肤及全身过敏反应', 1),
('局麻药（酰胺类）', 'DRUG', '利多卡因、布比卡因、罗哌卡因等酰胺类局麻药', '酰胺类局麻药过敏较酯类少见', 1),
('局麻药（酯类）', 'DRUG', '普鲁卡因等酯类局麻药', '酯类局麻药代谢产物可致过敏反应', 1),
('肌松药（琥珀胆碱）', 'DRUG', '去极化型神经肌肉阻滞剂', '可致组胺释放及罕见过敏性休克', 1),
('碘造影剂', 'DRUG', '碘海醇、碘克沙醇、泛影葡胺等含碘造影剂', '可致速发型过敏样反应，既往反应者需预处理评估', 1),
('钆造影剂', 'DRUG', '钆喷酸葡胺等钆类磁共振造影剂', '可致过敏样反应及肾源性系统性纤维化风险', 1),
('抗癫痫药（芳香族）', 'DRUG', '卡马西平、苯妥英钠、拉莫三嗪、奥卡西平等芳香族抗癫痫药', '可致重症药疹（SJS/TEN）等严重超敏反应', 1),
('巴比妥类', 'DRUG', '苯巴比妥等巴比妥类镇静抗癫痫药', '可致药疹及罕见过敏性休克', 1),
('阿片类', 'DRUG', '吗啡、芬太尼、曲马多等阿片类镇痛药', '可致组胺释放、瘙痒及罕见过敏反应', 1),
('肝素', 'DRUG', '抗凝血药肝素及其衍生物', '可致肝素诱导的血小板减少症及罕见过敏反应', 1),
('胰岛素', 'DRUG', '多肽类降糖药胰岛素制剂', '可致局部或全身过敏反应', 1),
('别嘌醇', 'DRUG', '黄嘌呤氧化酶抑制剂', '可致重症药疹，HLA-B*5801携带者风险更高', 1),
('铂类抗肿瘤药', 'DRUG', '顺铂、卡铂、奥沙利铂等铂类抗肿瘤药', '反复给药可致IgE介导过敏反应', 1),
('单克隆抗体', 'DRUG', '治疗性单克隆抗体类药物', '可致输液反应及IgE介导过敏反应', 1),
('聚乙二醇', 'DRUG', '药用辅料聚乙二醇及其衍生物', '可致IgE介导过敏，聚乙二醇化药物亦可能相关', 1),
('聚山梨酯80', 'DRUG', '药用辅料聚山梨酯80（吐温80）', '罕见过敏反应，部分生物制剂中需关注', 1),
('亚硫酸盐', 'DRUG', '亚硫酸钠、焦亚硫酸钠等抗氧剂', '可诱发支气管痉挛等超敏样反应，哮喘患者需注意', 1),
('苯甲醇', 'DRUG', '药用辅料苯甲醇（抑菌剂）', '可致接触性或全身过敏反应', 1),
('苯扎氯铵', 'DRUG', '季铵盐类消毒防腐剂', '可致接触性皮炎及罕见过敏反应', 1),
('氯己定', 'DRUG', '双胍类消毒防腐剂', '可致接触性皮炎及罕见过敏性休克', 1),
('硫柳汞', 'DRUG', '含汞防腐剂，曾用于疫苗制剂', '可致接触性过敏，疫苗中用量需关注', 1),
('甲醛', 'DRUG', '醛类消毒防腐剂', '可致接触性皮炎及呼吸道刺激', 1),
('药用明胶', 'DRUG', '胶囊壳、疫苗稳定剂等药用明胶', '可致IgE介导过敏，部分与α-Gal相关', 1),
('碘', 'DRUG', '含碘消毒剂及含碘制剂', '可致接触性皮炎及罕见过敏反应', 1),
('柠檬黄', 'DRUG', '合成着色剂柠檬黄（FD&C Yellow No.5）', '个别敏感个体可出现荨麻疹等反应', 1),
('胭脂红', 'DRUG', '合成着色剂胭脂红（胭脂虫红）', '可致IgE介导过敏反应', 1);

-- ---------------------------------------------------------------------
-- 7. 成分-过敏原规则（全部 PENDING，待管理员审核）
-- ---------------------------------------------------------------------
SET @src_drug := (SELECT source_id FROM knowledge_source WHERE source_name = '中国药典 2020 年版' ORDER BY source_id LIMIT 1);
SET @src_allergen := (SELECT source_id FROM knowledge_source WHERE source_name = 'WHO/IUIS Allergen Nomenclature' ORDER BY source_id LIMIT 1);

-- 青霉素类
INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'HIGH', '青霉素G为青霉素类β-内酰胺抗生素的代表药物，与青霉素类过敏原直接对应；用药前须询问青霉素过敏史', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '青霉素类' WHERE i.standard_name = '青霉素G';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'HIGH', '氨苄西林属氨基青霉素类，与青霉素类过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '青霉素类' WHERE i.standard_name = '氨苄西林';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'HIGH', '哌拉西林属酰脲类青霉素，与青霉素类过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '青霉素类' WHERE i.standard_name = '哌拉西林';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'HIGH', '苯唑西林属耐酶青霉素，与青霉素类过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '青霉素类' WHERE i.standard_name = '苯唑西林';

-- 头孢菌素类
INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '头孢氨苄为第一代头孢菌素，与头孢菌素类过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '头孢菌素类' WHERE i.standard_name = '头孢氨苄';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '头孢拉定为第一代头孢菌素，与头孢菌素类过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '头孢菌素类' WHERE i.standard_name = '头孢拉定';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '头孢唑林为第一代头孢菌素，与头孢菌素类过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '头孢菌素类' WHERE i.standard_name = '头孢唑林';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '头孢呋辛为第二代头孢菌素，与头孢菌素类过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '头孢菌素类' WHERE i.standard_name = '头孢呋辛';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '头孢克洛为第二代头孢菌素，与头孢菌素类过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '头孢菌素类' WHERE i.standard_name = '头孢克洛';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '头孢曲松为第三代头孢菌素，与头孢菌素类过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '头孢菌素类' WHERE i.standard_name = '头孢曲松';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '头孢他啶为第三代头孢菌素，与头孢菌素类过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '头孢菌素类' WHERE i.standard_name = '头孢他啶';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '头孢吡肟为第四代头孢菌素，与头孢菌素类过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '头孢菌素类' WHERE i.standard_name = '头孢吡肟';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'CROSS_REACTIVITY', 'LOW', '氨曲南为单环β-内酰胺类，与青霉素类交叉反应率低；与头孢他啶共享侧链，青霉素或头孢严重过敏者仍需谨慎', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '头孢菌素类' WHERE i.standard_name = '氨曲南';

-- 碳青霉烯类
INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'HIGH', '美罗培南属碳青霉烯类抗生素，与碳青霉烯类过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '碳青霉烯类' WHERE i.standard_name = '美罗培南';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'HIGH', '亚胺培南属碳青霉烯类抗生素，与碳青霉烯类过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '碳青霉烯类' WHERE i.standard_name = '亚胺培南';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'HIGH', '厄他培南属碳青霉烯类抗生素，与碳青霉烯类过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '碳青霉烯类' WHERE i.standard_name = '厄他培南';

-- 磺胺类
INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'HIGH', '磺胺甲噁唑属磺胺类抗菌药，与磺胺类过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '磺胺类' WHERE i.standard_name = '磺胺甲噁唑';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'HIGH', '磺胺嘧啶属磺胺类抗菌药，与磺胺类过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '磺胺类' WHERE i.standard_name = '磺胺嘧啶';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'RELATED', 'MEDIUM', '柳氮磺吡啶含磺胺吡啶结构，可能发生磺胺类相关超敏反应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '磺胺类' WHERE i.standard_name = '柳氮磺吡啶';

-- 喹诺酮类
INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '诺氟沙星属氟喹诺酮类抗菌药，与喹诺酮类过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '喹诺酮类' WHERE i.standard_name = '诺氟沙星';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '左氧氟沙星属氟喹诺酮类抗菌药，与喹诺酮类过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '喹诺酮类' WHERE i.standard_name = '左氧氟沙星';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '环丙沙星属氟喹诺酮类抗菌药，与喹诺酮类过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '喹诺酮类' WHERE i.standard_name = '环丙沙星';

-- 大环内酯类
INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '阿奇霉素属大环内酯类抗生素，与大环内酯类过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '大环内酯类' WHERE i.standard_name = '阿奇霉素';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '克拉霉素属大环内酯类抗生素，与大环内酯类过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '大环内酯类' WHERE i.standard_name = '克拉霉素';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '红霉素属大环内酯类抗生素，与大环内酯类过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '大环内酯类' WHERE i.standard_name = '红霉素';

-- 林可酰胺类
INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '克林霉素属林可酰胺类抗生素，与林可酰胺类过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '林可酰胺类' WHERE i.standard_name = '克林霉素';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '林可霉素属林可酰胺类抗生素，与林可酰胺类过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '林可酰胺类' WHERE i.standard_name = '林可霉素';

-- 四环素类
INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '多西环素属四环素类抗生素，与四环素类过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '四环素类' WHERE i.standard_name = '多西环素';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '四环素属四环素类抗生素，与四环素类过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '四环素类' WHERE i.standard_name = '四环素';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '米诺环素属四环素类抗生素，与四环素类过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '四环素类' WHERE i.standard_name = '米诺环素';

-- 糖肽类 / 硝基咪唑类
INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'HIGH', '万古霉素属糖肽类抗生素，可致红人综合征及IgE介导的过敏反应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '糖肽类' WHERE i.standard_name = '万古霉素';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '替考拉宁属糖肽类抗生素，与糖肽类过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '糖肽类' WHERE i.standard_name = '替考拉宁';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '甲硝唑属硝基咪唑类抗菌药，与硝基咪唑类过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '硝基咪唑类' WHERE i.standard_name = '甲硝唑';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '替硝唑属硝基咪唑类抗菌药，与硝基咪唑类过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '硝基咪唑类' WHERE i.standard_name = '替硝唑';

-- 抗结核药物
INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '异烟肼为抗结核一线药物，与抗结核药物过敏原类别对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '抗结核药物' WHERE i.standard_name = '异烟肼';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '利福平为抗结核一线药物，与抗结核药物过敏原类别对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '抗结核药物' WHERE i.standard_name = '利福平';

-- 非甾体抗炎药与解热镇痛药
INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'HIGH', '阿司匹林属非甾体抗炎药，可诱发哮喘、荨麻疹等超敏反应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '非甾体抗炎药' WHERE i.standard_name = '阿司匹林';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'HIGH', '阿司匹林本身可作为独立过敏原，与非甾体抗炎药类规则并行', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '阿司匹林' WHERE i.standard_name = '阿司匹林';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '布洛芬属非甾体抗炎药，与非甾体抗炎药过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '非甾体抗炎药' WHERE i.standard_name = '布洛芬';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '双氯芬酸属非甾体抗炎药，与非甾体抗炎药过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '非甾体抗炎药' WHERE i.standard_name = '双氯芬酸';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'RELATED', 'LOW', '塞来昔布为选择性COX-2抑制剂，NSAIDs超敏者仍应慎用', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '非甾体抗炎药' WHERE i.standard_name = '塞来昔布';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'HIGH', '对乙酰氨基酚本身可致罕见但严重的皮肤及全身过敏反应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '对乙酰氨基酚' WHERE i.standard_name = '对乙酰氨基酚';

-- 局麻药
INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '利多卡因属酰胺类局麻药，与酰胺类局麻药过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '局麻药（酰胺类）' WHERE i.standard_name = '利多卡因';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'HIGH', '普鲁卡因属酯类局麻药，与酯类局麻药过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '局麻药（酯类）' WHERE i.standard_name = '普鲁卡因';

-- 造影剂
INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'HIGH', '碘海醇为非离子型碘造影剂，与碘造影剂过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '碘造影剂' WHERE i.standard_name = '碘海醇';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'HIGH', '碘克沙醇为非离子型二聚体碘造影剂，与碘造影剂过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '碘造影剂' WHERE i.standard_name = '碘克沙醇';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'HIGH', '钆喷酸葡胺为钆类磁共振造影剂，与钆造影剂过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '钆造影剂' WHERE i.standard_name = '钆喷酸葡胺';

-- 抗癫痫药
INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'HIGH', '卡马西平为芳香族抗癫痫药，可致重症药疹等严重超敏反应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '抗癫痫药（芳香族）' WHERE i.standard_name = '卡马西平';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '苯妥英钠为芳香族抗癫痫药，与芳香族抗癫痫药过敏原对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '抗癫痫药（芳香族）' WHERE i.standard_name = '苯妥英钠';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'HIGH', '拉莫三嗪为芳香族抗癫痫药，可致重症药疹等严重超敏反应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '抗癫痫药（芳香族）' WHERE i.standard_name = '拉莫三嗪';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '苯巴比妥为巴比妥类抗癫痫药，与巴比妥类过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '巴比妥类' WHERE i.standard_name = '苯巴比妥';

-- 阿片类
INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '吗啡为阿片类镇痛药，可致组胺释放及罕见过敏反应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '阿片类' WHERE i.standard_name = '吗啡';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '芬太尼为阿片类镇痛药，与阿片类过敏原直接对应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '阿片类' WHERE i.standard_name = '芬太尼';

-- 其他药物
INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '肝素可致肝素诱导的血小板减少症及罕见过敏反应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '肝素' WHERE i.standard_name = '肝素';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '胰岛素制剂可致局部或全身过敏反应', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '胰岛素' WHERE i.standard_name = '胰岛素';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'HIGH', '别嘌醇可致重症药疹，HLA-B*5801携带者风险更高', @src_drug, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '别嘌醇' WHERE i.standard_name = '别嘌醇';

-- 辅料相关规则
INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '药用明胶来源于动物胶原，可致IgE介导过敏', @src_allergen, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '药用明胶' WHERE i.standard_name = '明胶';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'LOW', '聚乙二醇可致IgE介导过敏，聚乙二醇化药物亦可能相关', @src_allergen, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '聚乙二醇' WHERE i.standard_name = '聚乙二醇400';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'LOW', '聚山梨酯80为常用增溶剂，罕见过敏反应', @src_allergen, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '聚山梨酯80' WHERE i.standard_name = '聚山梨酯80';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '亚硫酸盐可诱发支气管痉挛等超敏样反应，哮喘患者需注意', @src_allergen, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '亚硫酸盐' WHERE i.standard_name = '亚硫酸钠';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '苯甲醇作为抑菌剂可致接触性或全身过敏反应', @src_allergen, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '苯甲醇' WHERE i.standard_name = '苯甲醇';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'LOW', '柠檬黄为合成色素，个别敏感个体可出现荨麻疹等反应', @src_allergen, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '柠檬黄' WHERE i.standard_name = '柠檬黄';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'DIRECT', 'MEDIUM', '胭脂红（胭脂虫红）可致IgE介导过敏反应', @src_allergen, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '胭脂红' WHERE i.standard_name = '胭脂红';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'RELATED', 'LOW', '乳糖不耐受由乳糖酶缺乏引起，非IgE介导；乳糖过敏罕见', @src_allergen, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '乳糖' WHERE i.standard_name = '乳糖';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'RELATED', 'LOW', '精制花生油蛋白残留低；冷压或未精制花生油仍可能含致敏蛋白', @src_allergen, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '花生' WHERE i.standard_name = '花生油';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'RELATED', 'LOW', '精制大豆油蛋白残留低，敏感个体仍需注意', @src_allergen, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '大豆' WHERE i.standard_name = '大豆油';

INSERT IGNORE INTO ingredient_allergen (ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status)
SELECT i.ingredient_id, a.allergen_id, 'RELATED', 'LOW', '大豆卵磷脂蛋白残留低，但大豆过敏个体应关注来源', @src_allergen, 'PENDING'
FROM ingredient i JOIN allergen a ON a.standard_name = '大豆' WHERE i.standard_name = '卵磷脂';

COMMIT;

-- ---------------------------------------------------------------------
-- 8. 执行后核对（可选）
-- ---------------------------------------------------------------------
SELECT 'ingredient' AS table_name, COUNT(*) AS total FROM ingredient
UNION ALL SELECT 'allergen', COUNT(*) FROM allergen
UNION ALL SELECT 'ingredient_allergen', COUNT(*) FROM ingredient_allergen
UNION ALL SELECT 'rule_pending', COUNT(*) FROM ingredient_allergen WHERE review_status = 'PENDING'
UNION ALL SELECT 'knowledge_source', COUNT(*) FROM knowledge_source;
