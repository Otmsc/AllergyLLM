package com.allergyllm.platform.symptom;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.knowledge.Drug;
import com.allergyllm.platform.knowledge.DrugIngredient;
import com.allergyllm.platform.knowledge.Ingredient;
import com.allergyllm.platform.llm.LlmService;
import com.allergyllm.platform.llm.LlmTurn;
import com.allergyllm.platform.mapper.DrugIngredientMapper;
import com.allergyllm.platform.mapper.DrugMapper;
import com.allergyllm.platform.mapper.IngredientMapper;
import com.allergyllm.platform.mapper.MedicationRecordMapper;
import com.allergyllm.platform.mapper.ProfileAllergyMapper;
import com.allergyllm.platform.mapper.SymptomAnalysisMapper;
import com.allergyllm.platform.medication.MedicationRecord;
import com.allergyllm.platform.profile.ProfileService;
import com.allergyllm.platform.profile.dto.ProfileView;
import com.allergyllm.platform.symptom.dto.SymptomAnalysisView;
import com.allergyllm.platform.symptom.dto.SymptomClarifyView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 过敏症状分析（DEC-104 起，DEC-106 升级为「模型按需追问 + 如实说明」）。
 *
 * 红线：
 * 1) 紧急症状先短路：命中关键词直接返回 EMERGENCY 就医警示，**不调用 LLM、不追问**；
 * 2) LLM 在同一次调用里自行决定「先追问（CLARIFY，至多 2 轮、每轮至多 3 题）」或「直接分析（ANALYZE）」；
 *    追问选项由模型按需生成，但题数/选项数/必含「不知道」/禁用词等硬约束由后端校验兜底；
 * 3) 线索只给定性「较可能 / 可能 / 需排除」，不输出百分比；过敏原须具体或标注类别推测；
 * 4) 信息不足且无法再补充（用户跳过 / 不知道 / 轮次用尽）时，必须如实说明「缺少什么 → 无法判断什么 → 下次怎么做」；
 * 5) 记录只存结构化结论与输入摘要，不存模型原始输出。
 */
@Service
public class SymptomAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(SymptomAnalysisService.class);

    public static final String TRIAGE_EMERGENCY = "EMERGENCY";
    public static final String TRIAGE_URGENT = "URGENT";
    public static final String TRIAGE_ROUTINE = "ROUTINE";
    public static final int MAX_CLARIFY_ROUNDS = 2;

    private static final String UNKNOWN_OPTION_ID = "unknown";
    private static final String UNKNOWN_OPTION_LABEL = "不知道 / 说不清";
    /** DEC-107：否定选项（没有 / 以上都没有），避免用户只能选某个症状或「不知道」导致误判。 */
    private static final String NONE_OPTION_ID = "none";
    private static final String NONE_OPTION_LABEL_SINGLE = "没有";
    private static final String NONE_OPTION_LABEL_MULTI = "以上都没有";
    private static final int MAX_QUESTIONS = 3;
    private static final int MAX_OPTIONS = 6;
    private static final int MAX_QUESTION_LEN = 80;
    private static final int MAX_OPTION_LEN = 24;
    /** 选项里不允许出现用药建议（追问只收集信息，不给治疗方案）。 */
    private static final Pattern OPTION_BLOCK = Pattern.compile(
            "建议(服|用|吃|涂)|应该(服|用|吃|停)|可以(服|用|吃)|停药|加量|减量|涂抹|口服(一|两|半|片|粒|次)|剂量|毫克|mg\\b");
    private static final Pattern UNKNOWN_OPTION_TEXT = Pattern.compile("不知道|说不清|不清楚|不确定|记不清|没注意");
    /** 否定选项文案（模型可能写成「没有其他症状」等，统一归到 none）。 */
    private static final Pattern NONE_OPTION_TEXT = Pattern.compile(
            "^(没有|无|无此类|均无|都没有|均没有|以上都没有|没有以上|没有其他|没有这类|没有此类|没有这种情况|未出现|不存在)");
    /** 题干在问「有没有 / 是否 / 还有其他」，必须有否定选项。 */
    private static final Pattern NONE_QUESTION_HINT = Pattern.compile(
            "有没有|是否|还有|其他|伴随|除.{0,8}外|还出现|还存在");

    /** 紧急关键词（安全底线）：命中任一即直接急救提示，不进入 LLM、不追问。 */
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
            "你是安全用药平台的过敏症状分诊助手。用户刚服用了一种药（可能来自拍照识别并经本人确认），随后出现了症状。",
            "你的任务：判断是否需要先向用户确认几个关键信息（最多 2 轮、每轮最多 3 题，用户可跳过），或直接给出分诊分析。",
            "",
            "【安全】若描述或已有信息显示呼吸困难、喉头水肿、嘴唇或舌头肿胀、意识模糊、晕厥、休克等严重表现，必须直接 ANALYZE 且 triageLevel=EMERGENCY，不得追问。",
            "",
            "【什么时候追问】只有缺少「会明显改变判断」的关键信息时才追问，例如：症状距服药的出现时间、症状范围与部位、是否伴呼吸不畅/肿胀/发热、以前是否吃过这个药。",
            "追问要求：输出 action=\"CLARIFY\"；questions 最多 3 题；每题是普通人能答的选择题，选项 2~5 个；每题必须包含一个 label 为「不知道 / 说不清」、id 为 unknown 的选项；凡是问「有没有 / 是否 / 还有其他 / 伴随表现」的题或多选题，还必须给出否定选项：单选 id 为 none、label「没有」，多选 id 为 none、label「以上都没有」，不能只给「不知道」；选项标签不超过 20 字且只是描述（如「服药后 30 分钟内」），不得是任何用药/处理建议；不要问姓名/手机号等身份信息；不要问「你觉得是什么病」。",
            "若信息已足够、或最后可追问轮次已用尽、或用户已跳过/选了不知道，则输出 action=\"ANALYZE\"。",
            "",
            "【输出格式】严格 JSON，不要 Markdown 代码块、不要解释。",
            "1) 追问：{\"action\":\"CLARIFY\",\"intro\":\"一句说明为什么问\",\"questions\":[{\"id\":\"q1\",\"text\":\"问题\",\"multi\":false,\"options\":[{\"id\":\"o1\",\"label\":\"选项\"},{\"id\":\"none\",\"label\":\"没有\"},{\"id\":\"unknown\",\"label\":\"不知道 / 说不清\"}]}]}",
            "2) 分析：{\"action\":\"ANALYZE\",\"triageLevel\":\"EMERGENCY|URGENT|ROUTINE\",\"suspectedTriggers\":[{\"allergenName\":\"\",\"likelihood\":\"较可能|可能|需排除\",\"basis\":\"\"}],\"suspectedDrugs\":[{\"drugName\":\"\",\"likelihood\":\"较可能|可能|需排除\",\"basis\":\"\"}],\"advice\":{\"department\":\"\",\"urgency\":\"\",\"selfCare\":[\"\"],\"redFlags\":[\"\"]},\"missingInfo\":[\"建议补充的信息\"],\"limitations\":[{\"missing\":\"缺少什么信息\",\"impact\":\"因此无法判断什么\",\"suggestion\":\"下次可以怎么做\"}]}",
            "",
            "【内容纪律】",
            "- 禁止输出百分比或置信度数字；likelihood 只能取 较可能 / 可能 / 需排除。",
            "- 不一定是过敏：面部小红点/痘痘等也可能是痤疮、毛囊炎、病毒疹等；若症状更符合非过敏原因，必须在 suspectedTriggers 里少列或明确写出「不一定是过敏」。",
            "- suspectedDrugs 第一位必须是用户刚服用的药品（已知）：有线索写「可能」或「较可能」，没有依据也要列并标「需排除」，不得编造用户未提供的事实。",
            "- 食物过敏只在描述出现进食后荨麻疹、肿胀、腹痛呕吐等典型表现时才列入，否则不列。",
            "- 过敏原名称要么是具体物质名（可用档案中的标准名），要么写成「某类物质（类别推测）」；来自档案之外、纯根据描述推测的，basis 里要写明「仅根据描述推测」。",
            "- 信息不足且无法再补充时，必须写 limitations（至少 1 条）：缺少什么信息 → 因此无法判断什么 → 下次建议怎么做（例如：缺少服药与症状出现的时间间隔，无法判断是否为速发型过敏反应；下次服药后建议记录服药时间与症状出现时间）。",
            "- 用户明确回答「没有 / 以上都没有」的项目视为阴性信息，不要当成「不知道 / 缺失」处理。",
            "- 不做诊断，不给处方剂量。");

    private final SymptomAnalysisMapper symptomMapper;
    private final ProfileService profileService;
    private final ProfileAllergyMapper profileAllergyMapper;
    private final MedicationRecordMapper medicationRecordMapper;
    private final DrugMapper drugMapper;
    private final DrugIngredientMapper drugIngredientMapper;
    private final IngredientMapper ingredientMapper;
    private final LlmService llmService;
    private final ObjectMapper objectMapper;

    public SymptomAnalysisService(SymptomAnalysisMapper symptomMapper, ProfileService profileService,
                                  ProfileAllergyMapper profileAllergyMapper,
                                  MedicationRecordMapper medicationRecordMapper,
                                  DrugMapper drugMapper, DrugIngredientMapper drugIngredientMapper,
                                  IngredientMapper ingredientMapper,
                                  LlmService llmService, ObjectMapper objectMapper) {
        this.symptomMapper = symptomMapper;
        this.profileService = profileService;
        this.profileAllergyMapper = profileAllergyMapper;
        this.medicationRecordMapper = medicationRecordMapper;
        this.drugMapper = drugMapper;
        this.drugIngredientMapper = drugIngredientMapper;
        this.ingredientMapper = ingredientMapper;
        this.llmService = llmService;
        this.objectMapper = objectMapper;
    }

    /** 追问前一轮的问答（用于提示词与缺失项合并）。 */
    public record PriorQa(String question, String answer) {
    }

    /** 一轮调用的结果：要么是追问卡片（clarify 非空），要么是分析结论（analysis 非空）。 */
    public record FlowOutcome(SymptomAnalysisView analysis, SymptomClarifyView clarify) {
        public static FlowOutcome ofAnalysis(SymptomAnalysisView analysis) {
            return new FlowOutcome(analysis, null);
        }

        public static FlowOutcome ofClarify(SymptomClarifyView clarify) {
            return new FlowOutcome(null, clarify);
        }
    }

    /** 命中紧急关键词的片段（供编排层先做确定性短路，不依赖模型）。 */
    public static Set<String> emergencyHits(String text) {
        return matches(EMERGENCY_PATTERN, text == null ? "" : text);
    }

    public static Set<String> urgentHits(String text) {
        return matches(URGENT_PATTERN, text == null ? "" : text);
    }

    /** 兼容旧入口（/api/symptom-analysis）：无药品上下文、不追问、直接分析。 */
    public SymptomAnalysisView analyze(Long userId, Long profileId, String symptomText) {
        FlowOutcome out = analyzeOrClarify(userId, profileId, null, null, symptomText, List.of(),
                1, MAX_CLARIFY_ROUNDS, true);
        return out.analysis();
    }

    /**
     * 症状分析/追问入口（DEC-106）。
     *
     * @param drugId       用户确认刚服用的药品（可为空）
     * @param drugName     药品名称（可为空；为空时尝试按 drugId 取库内名称）
     * @param symptomText  原始症状描述（追问场景传最初那句描述）
     * @param priorQa      之前各轮问答（含用户所选选项文案）
     * @param round        本轮若出题是第几轮（1 起）
     * @param maxRounds    最多追问轮数（2）
     * @param forceAnalyze 必须直接分析（已到轮次上限 / 用户跳过 / 旧接口）
     */
    public FlowOutcome analyzeOrClarify(Long userId, Long profileId, Long drugId, String drugName,
                                        String symptomText, List<PriorQa> priorQa,
                                        int round, int maxRounds, boolean forceAnalyze) {
        String text = symptomText == null ? "" : symptomText.trim();
        if (text.isEmpty()) {
            throw new BizException(ErrorCode.VALIDATION, "请先描述症状");
        }
        if (text.length() > 1000) {
            text = text.substring(0, 1000);
        }
        List<PriorQa> qa = priorQa == null ? List.of() : priorQa;

        // 0) 药品上下文（拍照识别后确认的药品）
        Map<String, Object> drugInfo = loadDrugInfo(drugId, drugName);
        String resolvedDrugName = drugInfo.get("name") == null ? drugName : String.valueOf(drugInfo.get("name"));

        // 1) 确定性分诊（先于 LLM，紧急直接短路、不追问）
        Set<String> emergency = emergencyHits(text);
        Set<String> urgent = urgentHits(text);
        String deterministicTriage = !emergency.isEmpty() ? TRIAGE_EMERGENCY
                : (!urgent.isEmpty() ? TRIAGE_URGENT : TRIAGE_ROUTINE);

        // 2) 档案线索（过敏原 + 近期用药），尽力而为，无档案不阻断
        List<String> profileAllergens = List.of();
        List<String> recentDrugs;
        ProfileView profile = null;
        try {
            profile = resolveProfile(userId, profileId);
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
        List<String> mergedRecent = new ArrayList<>();
        if (resolvedDrugName != null && !resolvedDrugName.isBlank()) {
            mergedRecent.add(resolvedDrugName);
        }
        if (profile != null) {
            try {
                List<MedicationRecord> records = medicationRecordMapper.selectList(
                        Wrappers.<MedicationRecord>lambdaQuery()
                                .eq(MedicationRecord::getProfileId, profile.profileId())
                                .orderByDesc(MedicationRecord::getStartDate)
                                .last("LIMIT 10"));
                for (MedicationRecord record : records) {
                    String n = record.getDrugNameSnapshot();
                    if (n != null && !n.isBlank() && !mergedRecent.contains(n)) {
                        mergedRecent.add(n);
                    }
                }
            } catch (Exception ex) {
                log.debug("症状分析读取用药记录失败: {}", ex.getMessage());
            }
        }
        recentDrugs = mergedRecent;

        // 3) 紧急短路：不调用 LLM、不追问
        if (TRIAGE_EMERGENCY.equals(deterministicTriage)) {
            SymptomAnalysisView view = emergencyView(emergency, profileAllergens, recentDrugs, resolvedDrugName);
            return FlowOutcome.ofAnalysis(persist(userId, profile == null ? null : profile.profileId(),
                    text, view, false));
        }

        // 4) 未配置 LLM：模板降级（同样如实说明局限）
        if (!llmService.available()) {
            SymptomAnalysisView view = templateView(deterministicTriage, profileAllergens, recentDrugs,
                    resolvedDrugName);
            return FlowOutcome.ofAnalysis(persist(userId, profile == null ? null : profile.profileId(),
                    text, view, false));
        }

        // 5) 调 LLM：模型自行决定 CLARIFY 或 ANALYZE
        boolean canClarify = !forceAnalyze && round <= Math.max(1, maxRounds);
        try {
            JsonNode root = callLlm(text, qa, round, maxRounds, canClarify, drugInfo, profileAllergens,
                    recentDrugs, deterministicTriage, false);
            String action = textOf(root, "action");
            if (canClarify && "CLARIFY".equalsIgnoreCase(action)) {
                List<SymptomClarifyView.Question> questions = normalizeQuestions(root, round);
                if (!questions.isEmpty()) {
                    String intro = defaultText(textOf(root, "intro"),
                            "为了判断是否与这个药有关，先确认几个问题（不记得可以选「不知道」）");
                    return FlowOutcome.ofClarify(new SymptomClarifyView(null, intro, round,
                            Math.max(1, maxRounds), true, questions));
                }
                // 模型给的题全部不合法 → 要求它直接分析（不再追问）
                root = callLlm(text, qa, round, maxRounds, false, drugInfo, profileAllergens,
                        recentDrugs, deterministicTriage, true);
            } else if ("CLARIFY".equalsIgnoreCase(action)) {
                // 已到轮次上限/跳过仍返回 CLARIFY → 强制再要一次分析
                root = callLlm(text, qa, round, maxRounds, false, drugInfo, profileAllergens,
                        recentDrugs, deterministicTriage, true);
            }
            SymptomAnalysisView view = parseAnalysis(root, deterministicTriage, emergency, urgent,
                    profileAllergens, recentDrugs, resolvedDrugName, qa, forceAnalyze);
            return FlowOutcome.ofAnalysis(persist(userId, profile == null ? null : profile.profileId(),
                    text, view, true));
        } catch (Exception ex) {
            log.warn("症状分析 LLM 调用/解析失败，降级为模板：{}", ex.getMessage());
            SymptomAnalysisView view = templateView(deterministicTriage, profileAllergens, recentDrugs,
                    resolvedDrugName);
            return FlowOutcome.ofAnalysis(persist(userId, profile == null ? null : profile.profileId(),
                    text, view, false));
        }
    }

    private ProfileView resolveProfile(Long userId, Long profileId) {
        if (profileId != null) {
            return profileService.get(userId, profileId);
        }
        List<ProfileView> accessible = profileService.listAccessible(userId);
        return accessible.stream().filter(p -> p.isDefault() != null && p.isDefault() == 1)
                .findFirst().orElse(accessible.stream().findFirst().orElse(null));
    }

    // ---------------- 药品上下文 ----------------

    private Map<String, Object> loadDrugInfo(Long drugId, String drugName) {
        Map<String, Object> info = new LinkedHashMap<>();
        Drug drug = null;
        try {
            if (drugId != null) {
                drug = drugMapper.selectById(drugId);
            }
        } catch (Exception ex) {
            log.debug("症状分析读取药品失败: {}", ex.getMessage());
        }
        if (drug != null) {
            info.put("name", drug.getGenericName());
            info.put("brandName", drug.getBrandName());
            info.put("strength", drug.getStrength());
            info.put("manufacturer", drug.getManufacturer());
            List<String> ingredients = new ArrayList<>();
            try {
                List<DrugIngredient> links = drugIngredientMapper.selectList(
                        Wrappers.<DrugIngredient>lambdaQuery().eq(DrugIngredient::getDrugId, drug.getDrugId()));
                List<Long> ingredientIds = links.stream().map(DrugIngredient::getIngredientId)
                        .filter(Objects::nonNull).distinct().toList();
                if (!ingredientIds.isEmpty()) {
                    Map<Long, String> names = new LinkedHashMap<>();
                    for (Ingredient item : ingredientMapper.selectBatchIds(ingredientIds)) {
                        names.put(item.getIngredientId(), item.getStandardName());
                    }
                    for (Long id : ingredientIds) {
                        String n = names.get(id);
                        if (n != null) ingredients.add(n);
                    }
                }
            } catch (Exception ex) {
                log.debug("症状分析读取药品成分失败: {}", ex.getMessage());
            }
            info.put("ingredients", ingredients);
        } else {
            info.put("name", drugName);
        }
        return info;
    }

    // ---------------- LLM 调用 ----------------

    private JsonNode callLlm(String text, List<PriorQa> qa, int round, int maxRounds, boolean allowClarify,
                             Map<String, Object> drugInfo, List<String> profileAllergens,
                             List<String> recentDrugs, String deterministicTriage,
                             boolean forceAnalyze) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("drug", drugInfo == null ? Map.of() : drugInfo);
        payload.put("symptomText", text);
        payload.put("profileAllergens", profileAllergens);
        payload.put("recentDrugs", recentDrugs);
        payload.put("priorQa", qa.stream().map(item -> Map.of(
                "question", item.question() == null ? "" : item.question(),
                "answer", item.answer() == null ? "" : item.answer())).toList());
        payload.put("round", round);
        payload.put("maxRounds", Math.max(1, maxRounds));
        payload.put("deterministicTriage", deterministicTriage);
        payload.put("allowClarify", allowClarify && !forceAnalyze);
        payload.put("forceAnalyze", forceAnalyze);
        String userPrompt = objectMapper.writeValueAsString(payload);
        var reply = llmService.chat(List.of(LlmTurn.system(SYSTEM_PROMPT), LlmTurn.user(userPrompt)));
        return objectMapper.readTree(stripCodeFence(reply.content()));
    }

    // ---------------- 追问题目校验（硬约束兜底） ----------------

    /**
     * 校验并归一化模型给出的题目：最多 3 题、每题 2~6 个选项、必含「不知道」、过滤用药建议类选项、
     * 归一化 id。全部不合法则返回空列表（由调用方强制转分析）。
     */
    List<SymptomClarifyView.Question> normalizeQuestions(JsonNode root, int round) {
        JsonNode arr = root == null ? null : root.path("questions");
        if (arr == null || !arr.isArray()) {
            JsonNode nested = root == null ? null : root.path("clarify").path("questions");
            arr = nested != null && nested.isArray() ? nested : null;
        }
        List<SymptomClarifyView.Question> questions = new ArrayList<>();
        if (arr == null) {
            return questions;
        }
        Set<String> seenLabels = new LinkedHashSet<>();
        int qIndex = 0;
        for (JsonNode q : arr) {
            if (questions.size() >= MAX_QUESTIONS) break;
            String qText = defaultText(textOf(q, "text"), "").trim();
            if (qText.isEmpty()) continue;
            if (qText.length() > MAX_QUESTION_LEN) qText = qText.substring(0, MAX_QUESTION_LEN);
            if (seenLabels.contains(qText)) continue;
            boolean multi = q.path("multi").asBoolean(false);
            // DEC-107：多选题或「有没有 / 是否 / 还有其他」类题必须有否定选项（没有 / 以上都没有）
            boolean needNone = multi || NONE_QUESTION_HINT.matcher(qText).find();
            // 预留 unknown + （必要时）none 的位置，普通选项最多 MAX_OPTIONS - 预留
            int maxRegular = MAX_OPTIONS - 1 - (needNone ? 1 : 0);
            List<SymptomClarifyView.Option> regular = new ArrayList<>();
            String unknownLabel = null;
            String noneLabel = null;
            JsonNode optArr = q.path("options");
            if (!optArr.isArray()) continue;
            int oIndex = 0;
            Set<String> optLabels = new LinkedHashSet<>();
            for (JsonNode o : optArr) {
                String label = defaultText(textOf(o, "label"), "").trim();
                if (label.isEmpty() || label.length() > MAX_OPTION_LEN) continue;
                if (OPTION_BLOCK.matcher(label).find()) continue;
                if (!optLabels.add(label)) continue;
                String id = textOf(o, "id");
                if (id == null || id.isBlank()) id = "q" + round + "_o" + (++oIndex);
                if (UNKNOWN_OPTION_TEXT.matcher(label).find() || UNKNOWN_OPTION_ID.equalsIgnoreCase(id)) {
                    if (unknownLabel == null) unknownLabel = label;
                    continue;
                }
                if (NONE_OPTION_TEXT.matcher(label).find() || NONE_OPTION_ID.equalsIgnoreCase(id)) {
                    if (noneLabel == null) noneLabel = label;
                    continue;
                }
                if (regular.size() >= maxRegular) continue;
                regular.add(new SymptomClarifyView.Option(id, label));
            }
            if (regular.isEmpty() && noneLabel == null) continue;
            List<SymptomClarifyView.Option> options = new ArrayList<>(regular);
            if (needNone && noneLabel == null) {
                // 硬约束：否定选项，模型没给就由代码补齐（放在 unknown 之前）
                noneLabel = multi ? NONE_OPTION_LABEL_MULTI : NONE_OPTION_LABEL_SINGLE;
            }
            if (noneLabel != null) {
                options.add(new SymptomClarifyView.Option(NONE_OPTION_ID, noneLabel));
            }
            // 硬约束：每题必须有「不知道 / 说不清」，模型没给就由代码补齐
            options.add(new SymptomClarifyView.Option(UNKNOWN_OPTION_ID,
                    unknownLabel == null ? UNKNOWN_OPTION_LABEL : unknownLabel));
            if (options.size() < 2) continue;
            seenLabels.add(qText);
            questions.add(new SymptomClarifyView.Question("q" + round + "_" + (++qIndex),
                    qText, multi, options));
        }
        return questions;
    }

    // ---------------- 分析结果解析 ----------------

    private SymptomAnalysisView parseAnalysis(JsonNode root, String deterministicTriage, Set<String> emergency,
                                              Set<String> urgent, List<String> profileAllergens,
                                              List<String> recentDrugs, String drugName, List<PriorQa> qa,
                                              boolean forceAnalyze) {
        String level = normalizeTriage(textOf(root, "triageLevel"));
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
                if (triggers.size() >= 5) break;
                String name = textOf(n, "allergenName");
                if (name == null || name.isBlank()) continue;
                String basis = textOf(n, "basis");
                if (!profileAllergens.contains(name)) {
                    String suffix = "仅根据描述推测（未在档案中）";
                    if (basis == null || basis.isBlank()) {
                        basis = suffix;
                    } else if (!basis.contains("仅根据描述推测")) {
                        basis = basis + "；" + suffix;
                    }
                }
                triggers.add(new SymptomAnalysisView.Trigger(name.trim(), likelihoodOf(n), basis));
            }
        }

        List<SymptomAnalysisView.DrugTrigger> drugs = new ArrayList<>();
        JsonNode drugArr = root.path("suspectedDrugs");
        boolean drugPresent = false;
        if (drugArr.isArray()) {
            for (JsonNode n : drugArr) {
                if (drugs.size() >= 5) break;
                String name = textOf(n, "drugName");
                if (name == null || name.isBlank()) continue;
                String basis = textOf(n, "basis");
                if (drugName != null && !drugName.isBlank() && drugName.equals(name.trim())) {
                    drugPresent = true;
                } else if (!recentDrugs.contains(name.trim())) {
                    String suffix = "仅根据描述推测（不在近 30 天用药记录中）";
                    if (basis == null || basis.isBlank()) {
                        basis = suffix;
                    } else if (!basis.contains("仅根据描述推测")) {
                        basis = basis + "；" + suffix;
                    }
                }
                drugs.add(new SymptomAnalysisView.DrugTrigger(name.trim(), likelihoodOf(n), basis));
            }
        }
        if (drugName != null && !drugName.isBlank() && !drugPresent) {
            // 用户确认服用的药必须出现在可疑药物中（至少标「需排除」）
            drugs.add(0, new SymptomAnalysisView.DrugTrigger(drugName, "需排除",
                    "用户刚服用的药品，分析结果未保留时自动补入，需医生核实是否与本次症状相关"));
        }

        JsonNode adviceNode = root.path("advice");
        String urgency = defaultText(textOf(adviceNode, "urgency"), urgencyOf(level));
        if (TRIAGE_EMERGENCY.equals(level) && !urgency.contains("120")) {
            urgency = "立即就医（拨打 120）";
        }
        SymptomAnalysisView.Advice advice = new SymptomAnalysisView.Advice(
                defaultText(textOf(adviceNode, "department"), "变态反应科或皮肤科"),
                urgency,
                stringList(adviceNode.path("selfCare")),
                stringList(adviceNode.path("redFlags")));
        List<String> missing = stringList(root.path("missingInfo")).stream().limit(4).toList();
        List<SymptomAnalysisView.Limitation> limitations = parseLimitations(root);
        boolean gapsForced = forceAnalyze; // 跳过/轮次用尽/强制分析：缺信息时必须有如实说明
        if (limitations.isEmpty() && gapsForced) {
            // 模型没写「信息不足说明」而用户又已无法补充 → 代码兜底如实说明
            limitations = missing.isEmpty()
                    ? List.of(new SymptomAnalysisView.Limitation(
                    "症状与服药的完整时间线及伴随表现",
                    "无法判断是否为药物相关的速发型或迟发型反应，当前结论仅供参考",
                    "下次服药后记录服药时间、症状出现时间与具体表现，就诊时一并告诉医生"))
                    : synthesizeLimitations(missing);
        }
        String reason = triageReasonFor(level, emergency, urgent);
        return new SymptomAnalysisView(null, level, reason, triggers, drugs, advice, missing,
                limitations, DISCLAIMER, true);
    }

    private List<SymptomAnalysisView.Limitation> parseLimitations(JsonNode root) {
        List<SymptomAnalysisView.Limitation> list = new ArrayList<>();
        JsonNode arr = root.path("limitations");
        if (arr.isArray()) {
            for (JsonNode n : arr) {
                if (list.size() >= 4) break;
                String missing = defaultText(textOf(n, "missing"), "").trim();
                String impact = defaultText(textOf(n, "impact"), "").trim();
                String suggestion = defaultText(textOf(n, "suggestion"), "").trim();
                if (missing.isEmpty() && impact.isEmpty()) continue;
                list.add(new SymptomAnalysisView.Limitation(missing, impact, suggestion));
            }
        }
        return list;
    }

    private List<SymptomAnalysisView.Limitation> synthesizeLimitations(List<String> missing) {
        List<SymptomAnalysisView.Limitation> list = new ArrayList<>();
        for (String item : missing) {
            if (list.size() >= 2) break;
            if (item == null || item.isBlank()) continue;
            list.add(new SymptomAnalysisView.Limitation(item.trim(),
                    "因缺少该信息，无法判断是否与本次用药直接相关，结论可能不够准确",
                    "下次出现类似情况时记录该信息，就诊时告诉医生"));
        }
        return list;
    }

    // ---------------- 紧急 / 模板视图 ----------------

    private SymptomAnalysisView emergencyView(Set<String> hits, List<String> profileAllergens,
                                              List<String> recentDrugs, String drugName) {
        String reason = "描述中出现：" + String.join("、", hits);
        List<String> selfCare = List.of(
                "立即拨打 120 或前往最近医院急诊，不要自行驾车",
                "平卧并保持呼吸道通畅，解开衣领",
                "如已确诊过敏并备有急救药（如肾上腺素笔），按医生指导使用",
                "停用可疑药物，记录服药时间与症状出现时间，带上药盒就诊");
        List<String> redFlags = List.of("呼吸困难或喉头受压", "意识不清、晕厥", "口唇/舌头迅速肿胀", "症状持续加重");
        List<SymptomAnalysisView.Trigger> triggers = profileAllergens.stream()
                .map(a -> new SymptomAnalysisView.Trigger(a, "可能", "来自你的过敏档案，需医生核实是否与本次反应相关"))
                .toList();
        List<SymptomAnalysisView.DrugTrigger> drugs = new ArrayList<>();
        if (drugName != null && !drugName.isBlank()) {
            drugs.add(new SymptomAnalysisView.DrugTrigger(drugName, "较可能",
                    "用户刚服用的药品，需医生核实是否与本次反应相关"));
        }
        for (String d : recentDrugs) {
            if (drugs.size() >= 3) break;
            if (d == null || d.isBlank() || d.equals(drugName)) continue;
            drugs.add(new SymptomAnalysisView.DrugTrigger(d, "可能", "近期用药记录，需医生核实是否为致敏药物"));
        }
        return new SymptomAnalysisView(null, TRIAGE_EMERGENCY, reason, triggers, drugs,
                new SymptomAnalysisView.Advice("急诊科/变态反应科", "立即就医（拨打 120）", selfCare, redFlags),
                List.of("症状出现时间", "服药与症状的先后顺序", "是否同时使用多种药物"),
                List.of(), DISCLAIMER, false);
    }

    private SymptomAnalysisView templateView(String triage, List<String> profileAllergens,
                                             List<String> recentDrugs, String drugName) {
        List<SymptomAnalysisView.Trigger> triggers = profileAllergens.stream()
                .map(a -> new SymptomAnalysisView.Trigger(a, "需排除", "来自你的过敏档案（当前未启用 AI 分析，仅列出档案记录）"))
                .toList();
        List<SymptomAnalysisView.DrugTrigger> drugs = new ArrayList<>();
        if (drugName != null && !drugName.isBlank()) {
            drugs.add(new SymptomAnalysisView.DrugTrigger(drugName, "需排除",
                    "用户刚服用的药品（当前未启用 AI 分析，仅列为待排除项）"));
        }
        for (String d : recentDrugs) {
            if (drugs.size() >= 3) break;
            if (d == null || d.isBlank() || d.equals(drugName)) continue;
            drugs.add(new SymptomAnalysisView.DrugTrigger(d, "需排除", "近期用药记录（当前未启用 AI 分析，仅列出用药史）"));
        }
        List<String> selfCare = List.of("记录症状出现时间与变化", "停用可疑药物并带上药盒就诊", "避免抓挠皮疹部位");
        List<String> redFlags = List.of("呼吸困难或喉头受压", "意识不清、晕厥", "口唇/舌头肿胀", "症状持续加重");
        List<SymptomAnalysisView.Limitation> limitations = List.of(new SymptomAnalysisView.Limitation(
                "当前未启用 AI 分析（模型不可用）",
                "只能给出分诊级别，无法进一步推断可能原因与相关线索",
                "症状持续或加重请及时就诊；下次可稍后重试分析，并记录服药时间与症状出现时间"));
        return new SymptomAnalysisView(null, triage, triageReasonFor(triage, Set.of(), Set.of()),
                triggers, drugs, new SymptomAnalysisView.Advice("变态反应科或皮肤科", urgencyOf(triage),
                selfCare, redFlags),
                List.of("症状出现时间", "服药与症状的先后顺序", "是否同时使用多种药物"),
                limitations, DISCLAIMER, false);
    }

    private SymptomAnalysisView persist(Long userId, Long profileId, String text,
                                        SymptomAnalysisView view, boolean llmUsed) {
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

    // ---------------- 工具方法 ----------------

    private static Set<String> matches(Pattern pattern, String text) {
        Set<String> hits = new LinkedHashSet<>();
        var m = pattern.matcher(text);
        while (m.find()) {
            hits.add(m.group());
        }
        return hits;
    }

    private String triageReasonFor(String level, Set<String> emergency, Set<String> urgent) {
        if (TRIAGE_EMERGENCY.equals(level)) {
            return emergency.isEmpty() ? "模型判定存在紧急表现" : "描述中出现：" + String.join("、", emergency);
        }
        if (TRIAGE_URGENT.equals(level)) {
            return urgent.isEmpty() ? "症状需要尽快就医评估" : "描述中出现需尽快就医的表现：" + String.join("、", urgent);
        }
        return "未出现呼吸困难、喉头水肿、意识模糊等紧急表现，按非紧急处理";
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

    /** 定性档位：不接受百分比；兼容旧字段 confidence 数字时映射为三档。 */
    private String likelihoodOf(JsonNode node) {
        String raw = textOf(node, "likelihood");
        if (raw != null && !raw.isBlank()) {
            String v = raw.trim();
            if (v.contains("较可能") || v.contains("很") || v.contains("高")) return "较可能";
            if (v.contains("需排除") || v.contains("排除") || v.contains("低") || v.contains("不太")) return "需排除";
            if (v.contains("可能")) return "可能";
        }
        JsonNode c = node.get("confidence");
        if (c != null && c.isNumber()) {
            double value = c.asDouble();
            if (value >= 0.65) return "较可能";
            if (value >= 0.35) return "可能";
            return "需排除";
        }
        return "可能";
    }

    private String textOf(JsonNode node, String field) {
        JsonNode v = node == null ? null : node.get(field);
        return v == null || v.isNull() ? null : v.asText();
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
        if (content == null) {
            return "";
        }
        // DEC-107：先剥离模型可能输出的 <think> 段，再去除 JSON 代码围栏
        String noThink = content.replaceAll("(?is)<think(?:ing)?>.*?</think(?:ing)?>", "")
                .replaceAll("(?is)<think(?:ing)?>.*$", "")
                .replaceAll("(?i)</think(?:ing)?>", "");
        return noThink.replaceAll("(?s)^```(?:json)?\\s*", "")
                .replaceAll("(?s)```$", "").trim();
    }
}
