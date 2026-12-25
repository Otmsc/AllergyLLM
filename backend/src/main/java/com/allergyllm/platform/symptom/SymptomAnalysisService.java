package com.hnucm.allergy.symptom;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hnucm.allergy.common.BizException;
import com.hnucm.allergy.common.ErrorCode;
import com.hnucm.allergy.llm.LlmService;
import com.hnucm.allergy.llm.LlmTurn;
import com.hnucm.allergy.medication.MedicationRecord;
import com.hnucm.allergy.mapper.MedicationRecordMapper;
import com.hnucm.allergy.mapper.ProfileAllergyMapper;
import com.hnucm.allergy.mapper.SymptomAnalysisMapper;
import com.hnucm.allergy.profile.ProfileService;
import com.hnucm.allergy.profile.dto.ProfileView;
import com.hnucm.allergy.symptom.dto.SymptomAnalysisView;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 过敏症状分析（DEC-104）。
 *
 * 红线：
 * 1) 紧急症状先短路：命中关键词直接返回 EMERGENCY 就医警示，**不调用 LLM**，避免「AI 说没事」；
 * 2) LLM 只做可能过敏原/药物推测与就诊建议，输出必须含固定免责声明，不构成诊断；
 * 3) 推测结果与当前档案过敏原/近期用药做交集校验，档案外的推测标注「仅根据描述推测」；
 * 4) 记录只存结构化结论与输入摘要，不存模型原始输出。
 */
@Service
public class SymptomAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(SymptomAnalysisService.class);

    public static final String TRIAGE_EMERGENCY = "EMERGENCY";
    public static final String TRIAGE_URGENT = "URGENT";
    public static final String TRIAGE_ROUTINE = "ROUTINE";

    /** 紧急关键词（安全底线）：命中任一即直接急救提示，不进入 LLM。 */
    private static final Pattern EMERGENCY_PATTERN = Pattern.compile(
            "呼吸困难|喘不上气|喘不过气|无法呼吸|窒息|喉头水肿|喉咙发紧|喉咙肿|嗓子肿|嘶哑|"
                    + "意识模糊|意识不清|昏迷|晕厥|晕倒|休克|血压下降|面色苍白|出冷汗|"
                    + "全身大片|大面积皮疹|口唇肿胀|嘴唇肿|舌头肿|眼睛肿得睁不开|"
                    + "胸闷|胸痛|心慌|心跳很快|抽搐|说不出话");

    /** 尽快就医（非立即急救）关键词。 */
    private static final Pattern URGENT_PATTERN = Pattern.compile(
            "高热|高烧|39度|40度|持续呕吐|反复呕吐|腹痛剧烈|剧烈腹痛|腹泻十多次|全身瘙痒剧烈|"
                    + "大片风团|扩散|加重|越来越|好几天|三天|一周|反复发作|夜间加重|满脸|双臂|双腿");

    private static final String DISCLAIMER =
            "以上为基于描述与档案线索的辅助分析，不构成诊断或处方；请以医生面诊结论为准。若症状加重或出现呼吸困难、喉头水肿、意识模糊等情况，请立即拨打 120。";

    private static final String SYSTEM_PROMPT = String.join("\n",
            "你是安全用药平台的过敏症状分诊助手。根据用户的症状描述、过敏档案与近期用药，给出「可能相关的过敏原/药物」与「就诊建议」。",
            "不要做诊断，不要给处方药剂量。必须只输出严格 JSON（不要 Markdown 代码块），字段：",
            "triageLevel（EMERGENCY|URGENT|ROUTINE）、",
            "suspectedTriggers（数组，每项 {allergenName, confidence=0~1, basis}）、",
            "suspectedDrugs（数组，每项 {drugName, confidence=0~1, basis}）、",
            "advice（{department, urgency, selfCare=字符串数组, redFlags=字符串数组}）、",
            "missingInfo（字符串数组，最多 4 条需要补充的信息）。",
            "约束：判断只能基于给定信息；档案里没有的过敏原若被推测，basis 必须写「仅根据描述推测」；",
            "若出现呼吸困难、喉头水肿、意识模糊等严重表现，triageLevel 必须为 EMERGENCY，并在 redFlags 中写明立即拨打 120。");

    private final SymptomAnalysisMapper symptomMapper;
    private final ProfileService profileService;
    private final ProfileAllergyMapper profileAllergyMapper;
    private final MedicationRecordMapper medicationRecordMapper;
    private final LlmService llmService;
    private final ObjectMapper objectMapper;

    public SymptomAnalysisService(SymptomAnalysisMapper symptomMapper, ProfileService profileService,
                                  ProfileAllergyMapper profileAllergyMapper,
                                  MedicationRecordMapper medicationRecordMapper,
                                  LlmService llmService, ObjectMapper objectMapper) {
        this.symptomMapper = symptomMapper;
        this.profileService = profileService;
        this.profileAllergyMapper = profileAllergyMapper;
        this.medicationRecordMapper = medicationRecordMapper;
        this.llmService = llmService;
        this.objectMapper = objectMapper;
    }

    public SymptomAnalysisView analyze(Long userId, Long profileId, String symptomText) {
        String text = symptomText == null ? "" : symptomText.trim();
        if (text.isEmpty()) {
            throw new BizException(ErrorCode.VALIDATION, "请先描述症状");
        }
        if (text.length() > 1000) {
            text = text.substring(0, 1000);
        }

        // 1) 确定性分诊（先于 LLM，紧急直接短路）
        Set<String> emergencyHits = matches(EMERGENCY_PATTERN, text);
        Set<String> urgentHits = matches(URGENT_PATTERN, text);
        String triage = !emergencyHits.isEmpty() ? TRIAGE_EMERGENCY
                : (!urgentHits.isEmpty() ? TRIAGE_URGENT : TRIAGE_ROUTINE);

        // 2) 档案线索（过敏原 + 近期用药），尽力而为，无档案不阻断
        List<String> profileAllergens = List.of();
        List<String> recentDrugs = List.of();
        ProfileView profile = null;
        try {
            if (profileId != null) {
                profile = profileService.get(userId, profileId);
            } else {
                profile = profileService.listAccessible(userId).stream()
                        .filter(p -> p.isDefault() != null && p.isDefault() == 1)
                        .findFirst()
                        .orElse(profileService.listAccessible(userId).stream().findFirst().orElse(null));
            }
        } catch (Exception ex) {
            log.debug("症状分析读取档案失败: {}", ex.getMessage());
        }
        if (profile != null) {
            try {
                profileAllergens = profileService.listAllergies(userId, profile.profileId()).stream()
                        .map(a -> a.allergenName()).filter(n -> n != null && !n.isBlank())
                        .distinct().toList();
            } catch (Exception ex) {
                log.debug("症状分析读取过敏记录失败: {}", ex.getMessage());
            }
        }
        try {
            List<MedicationRecord> records = medicationRecordMapper.selectList(
                    Wrappers.<MedicationRecord>lambdaQuery()
                            .eq(MedicationRecord::getProfileId, profile == null ? -1L : profile.profileId())
                            .orderByDesc(MedicationRecord::getStartDate)
                            .last("LIMIT 10"));
            recentDrugs = records.stream().map(MedicationRecord::getDrugNameSnapshot)
                    .filter(n -> n != null && !n.isBlank()).distinct().toList();
        } catch (Exception ex) {
            log.debug("症状分析读取用药记录失败: {}", ex.getMessage());
        }

        // 3) 紧急短路：不调用 LLM
        if (TRIAGE_EMERGENCY.equals(triage)) {
            SymptomAnalysisView view = emergencyView(text, emergencyHits, profileAllergens, recentDrugs);
            return persist(userId, profile == null ? null : profile.profileId(), text, view, false);
        }

        // 4) LLM 结构化分析（未配置时降级为模板）
        boolean llmUsed = false;
        SymptomAnalysisView view;
        if (llmService.available()) {
            try {
                String prompt = objectMapper.writeValueAsString(java.util.Map.of(
                        "symptomText", text,
                        "profileAllergens", profileAllergens,
                        "recentDrugs", recentDrugs,
                        "deterministicTriage", triage));
                var reply = llmService.chat(List.of(LlmTurn.system(SYSTEM_PROMPT), LlmTurn.user(prompt)));
                view = parseLlm(text, reply.content(), triage, profileAllergens, recentDrugs);
                llmUsed = true;
            } catch (Exception ex) {
                log.warn("症状分析 LLM 调用失败: {}", ex.getMessage());
                view = templateView(text, triage, profileAllergens, recentDrugs);
            }
        } else {
            view = templateView(text, triage, profileAllergens, recentDrugs);
        }
        return persist(userId, profile == null ? null : profile.profileId(), text, view, llmUsed);
    }

    // ---------- 紧急短路视图 ----------

    private SymptomAnalysisView emergencyView(String text, Set<String> hits,
                                              List<String> profileAllergens, List<String> recentDrugs) {
        String reason = "描述中出现：" + String.join("、", hits);
        List<String> selfCare = List.of(
                "立即拨打 120 或前往最近医院急诊，不要自行驾车",
                "平卧并保持呼吸道通畅，解开衣领",
                "如已确诊过敏并备有急救药（如肾上腺素笔），按医生指导使用",
                "停用可疑药物，记录服药时间与症状出现时间，带上药盒就诊");
        List<String> redFlags = List.of("呼吸困难或喉头受压", "意识不清、晕厥", "口唇/舌头迅速肿胀", "症状持续加重");
        List<SymptomAnalysisView.Trigger> triggers = profileAllergens.stream()
                .map(a -> new SymptomAnalysisView.Trigger(a, 0.5, "来自你的过敏档案，需医生核实是否与本次反应相关"))
                .toList();
        List<SymptomAnalysisView.DrugTrigger> drugs = recentDrugs.stream()
                .map(d -> new SymptomAnalysisView.DrugTrigger(d, 0.5, "近期用药记录，需医生核实是否为致敏药物"))
                .toList();
        return new SymptomAnalysisView(null, TRIAGE_EMERGENCY, reason, triggers, drugs,
                new SymptomAnalysisView.Advice("急诊科/变态反应科", "立即就医（拨打 120）", selfCare, redFlags),
                List.of("症状出现时间", "服药与症状的先后顺序", "是否同时使用多种药物"),
                DISCLAIMER, false);
    }

    // ---------- LLM 输出解析 ----------

    private SymptomAnalysisView parseLlm(String text, String content, String deterministicTriage,
                                         List<String> profileAllergens, List<String> recentDrugs) throws Exception {
        JsonNode root = objectMapper.readTree(stripCodeFence(content));
        String level = normalizeTriage(textOf(root, "triageLevel"));
        // 确定性分级只升不降：模型把 EMERGENCY 判低时以确定性为准
        if (TRIAGE_EMERGENCY.equals(deterministicTriage)) {
            level = TRIAGE_EMERGENCY;
        }
        if (TRIAGE_URGENT.equals(deterministicTriage) && TRIAGE_ROUTINE.equals(level)) {
            level = TRIAGE_URGENT;
        }
        List<SymptomAnalysisView.Trigger> triggers = new ArrayList<>();
        JsonNode arr = root.path("suspectedTriggers");
        if (arr.isArray()) {
            for (JsonNode n : arr) {
                String name = textOf(n, "allergenName");
                if (name == null || name.isBlank()) continue;
                String basis = textOf(n, "basis");
                if (!profileAllergens.contains(name)) {
                    basis = (basis == null || basis.isBlank() ? "" : basis + "；") + "仅根据描述推测（未在档案中）";
                }
                triggers.add(new SymptomAnalysisView.Trigger(name, confidenceOf(n), basis));
            }
        }
        List<SymptomAnalysisView.DrugTrigger> drugs = new ArrayList<>();
        JsonNode drugArr = root.path("suspectedDrugs");
        if (drugArr.isArray()) {
            for (JsonNode n : drugArr) {
                String name = textOf(n, "drugName");
                if (name == null || name.isBlank()) continue;
                String basis = textOf(n, "basis");
                if (!recentDrugs.contains(name)) {
                    basis = (basis == null || basis.isBlank() ? "" : basis + "；") + "仅根据描述推测（不在近 30 天用药记录中）";
                }
                drugs.add(new SymptomAnalysisView.DrugTrigger(name, confidenceOf(n), basis));
            }
        }
        JsonNode adviceNode = root.path("advice");
        SymptomAnalysisView.Advice advice = new SymptomAnalysisView.Advice(
                defaultText(textOf(adviceNode, "department"), "变态反应科或皮肤科"),
                defaultText(textOf(adviceNode, "urgency"), urgencyOf(level)),
                stringList(adviceNode.path("selfCare")),
                stringList(adviceNode.path("redFlags")));
        List<String> missing = stringList(root.path("missingInfo"));
        return new SymptomAnalysisView(null, level, "AI 结合症状描述与档案线索判断",
                triggers.stream().limit(5).toList(), drugs.stream().limit(5).toList(),
                advice, missing.stream().limit(4).toList(), DISCLAIMER, true);
    }

    // ---------- 无 LLM 时的模板降级 ----------

    private SymptomAnalysisView templateView(String text, String triage, List<String> profileAllergens,
                                             List<String> recentDrugs) {
        List<SymptomAnalysisView.Trigger> triggers = profileAllergens.stream()
                .map(a -> new SymptomAnalysisView.Trigger(a, 0.4, "来自你的过敏档案（当前未启用 AI 分析，仅列出档案记录）"))
                .toList();
        List<SymptomAnalysisView.DrugTrigger> drugs = recentDrugs.stream()
                .map(d -> new SymptomAnalysisView.DrugTrigger(d, 0.4, "近期用药记录（当前未启用 AI 分析，仅列出用药史）"))
                .toList();
        List<String> selfCare = List.of("记录症状出现时间与变化", "停用可疑药物并带上药盒就诊", "避免抓挠皮疹部位");
        List<String> redFlags = List.of("呼吸困难或喉头受压", "意识不清、晕厥", "口唇/舌头肿胀", "症状持续加重");
        return new SymptomAnalysisView(null, triage, "当前未启用 AI 分析，仅按描述给出分诊级别",
                triggers, drugs, new SymptomAnalysisView.Advice("变态反应科或皮肤科", urgencyOf(triage),
                selfCare, redFlags),
                List.of("症状出现时间", "服药与症状的先后顺序", "是否同时使用多种药物"), DISCLAIMER, false);
    }

    private SymptomAnalysisView persist(Long userId, Long profileId, String text, SymptomAnalysisView view, boolean llmUsed) {
        try {
            SymptomAnalysis analysis = new SymptomAnalysis();
            analysis.setUserId(userId);
            analysis.setProfileId(profileId);
            analysis.setSymptomText(text);
            analysis.setTriageLevel(view.triageLevel());
            analysis.setLlmUsed(llmUsed ? 1 : 0);
            analysis.setResultJson(objectMapper.writeValueAsString(view));
            analysis.setCreatedAt(LocalDateTime.now());
            symptomMapper.insert(analysis);
            return view.withAnalysisId(analysis.getAnalysisId());
        } catch (Exception ex) {
            log.warn("症状分析记录落库失败: {}", ex.getMessage());
            return view;
        }
    }

    // ---------- 工具方法 ----------

    private Set<String> matches(Pattern pattern, String text) {
        Set<String> hits = new LinkedHashSet<>();
        var m = pattern.matcher(text);
        while (m.find()) {
            hits.add(m.group());
        }
        return hits;
    }

    private String normalizeTriage(String value) {
        if (value == null) return TRIAGE_ROUTINE;
        String v = value.toUpperCase(Locale.ROOT);
        if (v.contains("EMERGENCY") || v.contains("立即")) return TRIAGE_EMERGENCY;
        if (v.contains("URGENT") || v.contains("尽快")) return TRIAGE_URGENT;
        return TRIAGE_ROUTINE;
    }

    private String urgencyOf(String triage) {
        return switch (triage) {
            case TRIAGE_EMERGENCY -> "立即就医（拨打 120）";
            case TRIAGE_URGENT -> "24 小时内就诊";
            default -> "观察，必要时门诊就诊";
        };
    }

    private String textOf(JsonNode node, String field) {
        JsonNode v = node == null ? null : node.get(field);
        return v == null || v.isNull() ? null : v.asText();
    }

    private double confidenceOf(JsonNode node) {
        JsonNode c = node.get("confidence");
        double value = c != null && c.isNumber() ? c.asDouble() : 0.5;
        return Math.max(0, Math.min(1, value));
    }

    private List<String> stringList(JsonNode node) {
        List<String> list = new ArrayList<>();
        if (node != null && node.isArray()) {
            for (JsonNode n : node) {
                String s = n.asText("");
                if (!s.isBlank()) list.add(s);
            }
        }
        return list;
    }

    private String defaultText(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private String stripCodeFence(String content) {
        return content == null ? "" : content.replaceAll("(?s)^```(?:json)?\\s*", "")
                .replaceAll("(?s)```$", "").trim();
    }
}
