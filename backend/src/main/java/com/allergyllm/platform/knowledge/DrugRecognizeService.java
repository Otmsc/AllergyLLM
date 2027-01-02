package com.allergyllm.platform.knowledge;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.knowledge.dto.DrugRecognizeView;
import com.allergyllm.platform.mapper.DrugAliasMapper;
import com.allergyllm.platform.mapper.DrugImageJobMapper;
import com.allergyllm.platform.mapper.DrugMapper;
import com.allergyllm.platform.llm.LlmProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 拍照识药（DEC-104）：图片 → OCR 文本 → 匹配本地药库候选药品。
 *
 * 红线：
 * 1) 只产出「候选药品」，不做任何风险结论；风险判定必须由用户确认药品后走规则引擎（RiskScreeningTool）；
 * 2) 识别失败/低置信度时给 warning 并要求人工确认，绝不静默给出结论；
 * 3) 原图只在识别期间落地（默认识别后即删），不写日志、不进训练；只留 SHA-256 与 OCR 文本。
 */
@Service
public class DrugRecognizeService {

    private static final Logger log = LoggerFactory.getLogger(DrugRecognizeService.class);

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_DONE = "DONE";
    public static final String STATUS_FAILED = "FAILED";
    public static final String STATUS_EXPIRED = "EXPIRED";

    private static final Set<String> ALLOWED_MIME = Set.of("image/jpeg", "image/png", "image/webp");
    private static final int MAX_OCR_TEXT = 4000;
    /** 通用可选词，避免把剂型/规格当药名匹配。 */
    private static final List<String> GENERIC_TERMS = List.of(
            "胶囊", "片", "颗粒", "口服溶液", "口服液", "注射液", "注射用", "混悬液", "滴眼液", "软膏", "乳膏",
            "糖浆", "散", "丸", "贴", "喷雾剂", "处方药", "非处方药", "OTC", "Rx", "国药准字", "规格", "每粒",
            "每片", "每支", "成人", "儿童", "请按说明书", "有效期", "生产日期", "产品批号");

    private static final Pattern OCR_TERM_SPLIT = Pattern.compile("[\\r\\n，,。.;；:：、|/\\\\\\s]+");
    private static final Pattern COMMAND_TOKEN = Pattern.compile("\"([^\"]+)\"|(\\S+)");

    private final DrugImageJobMapper jobMapper;
    private final DrugMapper drugMapper;
    private final DrugAliasMapper drugAliasMapper;
    private final DrugRecognizeProperties properties;
    private final LlmProperties llmProperties;
    private final ObjectMapper objectMapper;

    public DrugRecognizeService(DrugImageJobMapper jobMapper, DrugMapper drugMapper,
                                DrugAliasMapper drugAliasMapper, DrugRecognizeProperties properties,
                                LlmProperties llmProperties, ObjectMapper objectMapper) {
        this.jobMapper = jobMapper;
        this.drugMapper = drugMapper;
        this.drugAliasMapper = drugAliasMapper;
        this.properties = properties;
        this.llmProperties = llmProperties;
        this.objectMapper = objectMapper;
    }

    /** 上传图片 → 识别 → 匹配候选药品；返回 jobId，供前端确认或排障。 */
    public DrugRecognizeView recognize(Long userId, MultipartFile file) {
        long start = System.currentTimeMillis();
        byte[] bytes = readImage(file);

        DrugImageJob job = new DrugImageJob();
        job.setUserId(userId);
        job.setImageSha256(sha256(bytes));
        job.setStatus(STATUS_PENDING);
        job.setCreatedAt(LocalDateTime.now());
        job.setUpdatedAt(LocalDateTime.now());
        jobMapper.insert(job);

        Path tempFile = null;
        try {
            tempFile = writeTemp(bytes);
            String provider = null;
            String warning = null;
            String ocrText = null;

            // 1) LLM 视觉（可选，需网关支持 vision 模型）
            if (properties.isLlmVisionEnabled() && llmProperties.getApiKey() != null
                    && !llmProperties.getApiKey().isBlank()) {
                try {
                    ocrText = callLlmVision(bytes, file.getContentType());
                    provider = "LLM_VISION";
                } catch (Exception ex) {
                    warning = "AI 视觉识别不可用：" + shortMessage(ex);
                    log.warn("拍照识药 LLM 视觉失败: {}", ex.getMessage());
                }
            }

            // 2) 本地 OCR（主路径）
            if (ocrText == null || ocrText.isBlank()) {
                if (properties.isOcrEnabled() && properties.getOcrCommand() != null
                        && !properties.getOcrCommand().isBlank()) {
                    try {
                        ocrText = runExternalOcr(tempFile);
                        provider = "OCR";
                    } catch (Exception ex) {
                        warning = "OCR 识别不可用：" + shortMessage(ex);
                        log.warn("拍照识药 OCR 失败: {}", ex.getMessage());
                    }
                } else {
                    warning = "未配置图片识别能力，请手动核对药品名称";
                }
            }

            String text = ocrText == null ? "" : ocrText.strip();
            List<DrugRecognizeView.Candidate> candidates = text.isEmpty()
                    ? List.of() : matchCandidates(text);
            if (text.isEmpty()) {
                if (warning == null) {
                    warning = "未识别到有效文字，请手动选择药品或重新拍摄";
                }
            } else if (candidates.isEmpty()) {
                warning = (warning == null ? "" : warning + "；") + "未匹配到本地药库药品，请手动搜索药品名称";
            } else if (candidates.size() == 1) {
                warning = (warning == null ? "" : warning + "；") + "识别结果仅供参考，请核对药品名称后再比对";
            }

            job.setOcrText(text.length() > MAX_OCR_TEXT ? text.substring(0, MAX_OCR_TEXT) : text);
            job.setCandidatesJson(objectMapper.writeValueAsString(candidates));
            job.setProvider(provider);
            job.setConfidence(candidates.isEmpty() ? null : java.math.BigDecimal.valueOf(bestScore(candidates)));
            job.setStatus(candidates.isEmpty() && text.isEmpty() ? STATUS_FAILED : STATUS_DONE);
            job.setErrorMessage(candidates.isEmpty() && text.isEmpty() ? "未识别到有效文字" : null);
            job.setDurationMs((int) (System.currentTimeMillis() - start));
            job.setUpdatedAt(LocalDateTime.now());
            jobMapper.updateById(job);

            return new DrugRecognizeView(job.getJobId(), job.getStatus(), provider, job.getOcrText(),
                    warning, candidates.size(), candidates);
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("拍照识药异常: {}", ex.getMessage());
            job.setStatus(STATUS_FAILED);
            job.setErrorMessage(shortMessage(ex));
            job.setDurationMs((int) (System.currentTimeMillis() - start));
            job.setUpdatedAt(LocalDateTime.now());
            jobMapper.updateById(job);
            return new DrugRecognizeView(job.getJobId(), STATUS_FAILED, null, null,
                    "识别失败，请重试或手动搜索药品名称", 0, List.of());
        } finally {
            if (tempFile != null && properties.getImageRetainMinutes() <= 0) {
                try {
                    Files.deleteIfExists(tempFile);
                } catch (IOException ignored) {
                    // 清理临时文件失败不影响主流程
                }
            }
        }
    }

    /** 用户确认候选药品：回写 chosen_drug_id，供追溯「识别药 ≠ 确认药」。 */
    public void confirm(Long userId, Long jobId, Long drugId) {
        DrugImageJob job = jobMapper.selectById(jobId);
        if (job == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "识别记录不存在");
        }
        if (!userId.equals(job.getUserId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "识别记录不存在");
        }
        Drug drug = drugMapper.selectById(drugId);
        if (drug == null || drug.getDrugStatus() == null || drug.getDrugStatus() != 1) {
            throw new BizException(ErrorCode.NOT_FOUND, "药品不存在或已停用");
        }
        job.setChosenDrugId(drugId);
        job.setUpdatedAt(LocalDateTime.now());
        jobMapper.updateById(job);
    }

    /**
     * DEC-107：历史识别记录（当前用户最近 N 条有候选药品的识别作业）。
     * 只返回候选与确认药品，不返回原图（原图识别后即删），供识药页回看与一键还原。
     */
    public List<DrugRecognizeView.HistoryItem> history(Long userId, int limit) {
        int size = Math.min(Math.max(limit, 1), 20);
        final String sqlLimit = "LIMIT " + size;
        List<DrugImageJob> jobs = jobMapper.selectList(Wrappers.<DrugImageJob>lambdaQuery()
                .eq(DrugImageJob::getUserId, userId)
                .eq(DrugImageJob::getStatus, STATUS_DONE)
                .orderByDesc(DrugImageJob::getJobId)
                .last(sqlLimit));
        List<DrugRecognizeView.HistoryItem> items = new ArrayList<>();
        if (jobs == null) {
            return items;
        }
        for (DrugImageJob job : jobs) {
            if (job.getCandidatesJson() == null || job.getCandidatesJson().isBlank()) {
                continue;
            }
            List<DrugRecognizeView.Candidate> candidates;
            try {
                candidates = objectMapper.readValue(job.getCandidatesJson(),
                        new TypeReference<List<DrugRecognizeView.Candidate>>() { });
            } catch (Exception ex) {
                log.debug("历史识药候选解析失败 job={}: {}", job.getJobId(), ex.getMessage());
                continue;
            }
            if (candidates == null || candidates.isEmpty()) {
                continue;
            }
            String chosenName = null;
            if (job.getChosenDrugId() != null) {
                Long chosenId = job.getChosenDrugId();
                chosenName = candidates.stream()
                        .filter(c -> chosenId.equals(c.drugId()))
                        .map(DrugRecognizeView.Candidate::genericName)
                        .findFirst().orElse(null);
                if (chosenName == null) {
                    Drug chosen = drugMapper.selectById(chosenId);
                    chosenName = chosen == null ? null : chosen.getGenericName();
                }
            }
            items.add(new DrugRecognizeView.HistoryItem(job.getJobId(), job.getStatus(), job.getProvider(),
                    job.getCreatedAt(), job.getChosenDrugId(), chosenName, candidates.size(), candidates));
        }
        return items;
    }

    /** 候选匹配：以 OCR 文本命中的药品名/别名/批准文号为线索，按命中长度与精确度排序。 */
    List<DrugRecognizeView.Candidate> matchCandidates(String ocrText) {
        String normalized = ocrText.replace("\r", "").replace("\n", " ").replaceAll("\\s+", " ").trim();
        if (normalized.isEmpty()) {
            return List.of();
        }
        Map<Long, ScoredDrug> scored = new LinkedHashMap<>();

        // 1) 药品通用名 / 商品名 / 全名直接出现在 OCR 文本中
        List<Drug> drugs = drugMapper.selectList(Wrappers.<Drug>lambdaQuery()
                .eq(Drug::getDrugStatus, 1));
        for (Drug drug : drugs) {
            String hit = firstHit(normalized, drug);
            if (hit != null) {
                int score = hit.length() * 10;
                mergeScore(scored, drug, score, hit);
            }
        }

        // 2) 别名表：以 OCR 文本分词后作为别名线索匹配；别名命中同样视为直接命中
        String[] tokens = OCR_TERM_SPLIT.split(normalized);
        List<String> terms = new ArrayList<>();
        for (String token : tokens) {
            String clean = token.strip();
            if (clean.length() >= 2 && !GENERIC_TERMS.contains(clean)) {
                terms.add(clean);
            }
        }
        for (String term : terms) {
            List<DrugAlias> aliases = drugAliasMapper.selectList(Wrappers.<DrugAlias>lambdaQuery()
                    .likeRight(DrugAlias::getAliasName, term)
                    .last("LIMIT 20"));
            for (DrugAlias alias : aliases) {
                Drug drug = drugMapper.selectById(alias.getDrugId());
                if (drug == null || drug.getDrugStatus() == null || drug.getDrugStatus() != 1) {
                    continue;
                }
                String hit = alias.getAliasName();
                if (hit == null || hit.isBlank() || !normalized.contains(hit)) {
                    // likeRight 返回的前缀别名不一定出现在文本里，做二次校验
                    if (hit == null || !normalized.contains(term)) {
                        continue;
                    }
                    hit = term;
                }
                mergeScore(scored, drug, hit.length() * 9, hit);
            }
        }

        // 3) 批准文号（如 国药准字H20051234）直接匹配；从已加载的有效药品中比对，避免无命中时误召回
        Matcher m = Pattern.compile("国药准字\\s*[A-Za-z]?\\d{6,}").matcher(normalized);
        if (m.find()) {
            String approval = m.group().replaceAll("\\s+", "");
            for (Drug drug : drugs) {
                if (approval.equals(drug.getApprovalNo())) {
                    mergeScore(scored, drug, 100, approval);
                }
            }
        }

        return scored.values().stream()
                .sorted(Comparator.comparingInt((ScoredDrug s) -> s.score).reversed()
                        .thenComparingLong(s -> s.drug.getDrugId()))
                .limit(Math.max(1, properties.getMaxCandidates()))
                .map(s -> DrugRecognizeView.Candidate.from(s.drug, s.score, s.hit))
                .toList();
    }

    private String firstHit(String text, Drug drug) {
        List<String> names = new ArrayList<>();
        if (drug.getGenericName() != null && drug.getGenericName().length() >= 3) names.add(drug.getGenericName());
        if (drug.getBrandName() != null && drug.getBrandName().length() >= 2) names.add(drug.getBrandName());
        if (drug.getFullName() != null && drug.getFullName().length() >= 3) names.add(drug.getFullName());
        for (String name : names) {
            if (text.contains(name)) {
                return name;
            }
        }
        return null;
    }

    private void mergeScore(Map<Long, ScoredDrug> scored, Drug drug, int score, String hit) {
        ScoredDrug existing = scored.get(drug.getDrugId());
        if (existing == null) {
            scored.put(drug.getDrugId(), new ScoredDrug(drug, score, hit));
        } else if (score > existing.score) {
            existing.score = score;
            existing.hit = hit;
        }
    }

    private double bestScore(List<DrugRecognizeView.Candidate> candidates) {
        int max = candidates.stream().mapToInt(DrugRecognizeView.Candidate::score).max().orElse(0);
        // 粗粒度置信度：score ≥ 60 视为高，30–59 中，其余低
        if (max >= 60) return 0.85;
        if (max >= 30) return 0.60;
        return 0.35;
    }

    private byte[] readImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BizException(ErrorCode.VALIDATION, "请先选择要识别的药品图片");
        }
        if (file.getSize() > properties.getMaxImageBytes()) {
            throw new BizException(ErrorCode.VALIDATION, "图片过大，请压缩到 5MB 以内");
        }
        String mime = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        try {
            byte[] bytes = file.getBytes();
            if (!ALLOWED_MIME.contains(mime) || !looksLikeImage(bytes)) {
                throw new BizException(ErrorCode.VALIDATION, "仅支持 JPG / PNG / WebP 格式的药品图片");
            }
            return bytes;
        } catch (IOException ex) {
            throw new BizException(ErrorCode.VALIDATION, "读取图片失败，请重试");
        }
    }

    /** 魔数校验：不只看扩展名/声明的 Content-Type。 */
    private boolean looksLikeImage(byte[] b) {
        if (b == null || b.length < 12) return false;
        // JPEG: FF D8 FF
        if ((b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) return true;
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if ((b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') return true;
        // WebP: RIFF .... WEBP
        return b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P';
    }

    private Path writeTemp(byte[] bytes) throws IOException {
        Path dir = Paths.get(properties.getTempDir());
        Files.createDirectories(dir);
        String ext = bytes.length > 3 && (bytes[0] & 0xFF) == 0x89 ? ".png" : ".jpg";
        Path file = Files.createTempFile(dir, "scan-", ext);
        Files.write(file, bytes);
        return file;
    }

    private String runExternalOcr(Path image) {
        Path output = null;
        try {
            output = Files.createTempFile("scan-ocr-", ".txt");
            List<String> command = tokenize(properties.getOcrCommand(), image.toAbsolutePath().toString());
            ProcessBuilder builder = new ProcessBuilder(command);
            builder.redirectOutput(output.toFile());
            builder.redirectError(ProcessBuilder.Redirect.DISCARD);
            Process process = builder.start();
            boolean finished = process.waitFor(properties.getOcrTimeoutMs(), java.util.concurrent.TimeUnit.MILLISECONDS);
            if (!finished) {
                process.destroyForcibly();
                throw new IllegalArgumentException("OCR 处理超时（>" + properties.getOcrTimeoutMs() + "ms）");
            }
            if (process.exitValue() != 0) {
                throw new IllegalArgumentException("OCR 命令退出码 " + process.exitValue());
            }
            return Files.readString(output, StandardCharsets.UTF_8);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalArgumentException("OCR 处理被中断");
        } catch (IOException ex) {
            throw new IllegalArgumentException("OCR 命令执行失败：" + ex.getMessage());
        } finally {
            if (output != null) {
                try {
                    Files.deleteIfExists(output);
                } catch (IOException ignored) {
                    // 忽略
                }
            }
        }
    }

    private List<String> tokenize(String template, String filePath) {
        List<String> tokens = new ArrayList<>();
        Matcher matcher = COMMAND_TOKEN.matcher(template);
        while (matcher.find()) {
            String token = matcher.group(1) != null ? matcher.group(1) : matcher.group(2);
            tokens.add(token.replace("{file}", filePath));
        }
        if (tokens.isEmpty()) {
            throw new IllegalArgumentException("OCR 命令模板为空");
        }
        return tokens;
    }

    /** LLM 视觉（可选）：OpenAI 兼容 chat/completions 的 image_url 消息，要求只输出 JSON {drugNames:[...]}。 */
    private String callLlmVision(byte[] bytes, String mime) throws Exception {
        String model = properties.getLlmVisionModel() != null && !properties.getLlmVisionModel().isBlank()
                ? properties.getLlmVisionModel() : llmProperties.getModel();
        String dataUrl = "data:" + (mime == null ? "image/jpeg" : mime)
                + ";base64," + Base64.getEncoder().encodeToString(bytes);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("temperature", 0.1);
        body.put("max_tokens", 500);
        Map<String, Object> textPart = new LinkedHashMap<>();
        textPart.put("type", "text");
        textPart.put("text",
                "请识别这张药品包装图片上的药品名称（通用名、商品名）、规格与批准文号。只输出严格 JSON：{\"drugNames\":[\"...\"],\"approvalNo\":\"\",\"strength\":\"\"}，不要输出 Markdown 或解释。");
        Map<String, Object> imagePart = new LinkedHashMap<>();
        imagePart.put("type", "image_url");
        imagePart.put("image_url", Map.of("url", dataUrl));
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("role", "user");
        message.put("content", List.of(textPart, imagePart));
        body.put("messages", List.of(message));

        String baseUrl = llmProperties.getBaseUrl() == null ? "" : llmProperties.getBaseUrl().replaceAll("/+$", "");
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(Math.max(1000, llmProperties.getConnectTimeoutMs())))
                .build();
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/chat/completions"))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + llmProperties.getApiKey())
                .timeout(Duration.ofMillis(Math.max(5000, llmProperties.getTimeoutMs() * 2L)))
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body), StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IllegalStateException("视觉接口返回 " + response.statusCode());
        }
        JsonNode root = objectMapper.readTree(response.body());
        String content = root.path("choices").path(0).path("message").path("content").asText("");
        if (content.isBlank()) {
            throw new IllegalStateException("视觉接口无内容");
        }
        StringBuilder sb = new StringBuilder();
        try {
            JsonNode json = objectMapper.readTree(stripCodeFence(content));
            JsonNode names = json.path("drugNames");
            if (names.isArray()) {
                for (JsonNode n : names) {
                    sb.append(n.asText("")).append('\n');
                }
            }
            if (!json.path("approvalNo").asText("").isBlank()) {
                sb.append(json.path("approvalNo").asText("")).append('\n');
            }
        } catch (Exception ignored) {
            // 模型未按 JSON 输出时直接使用原文作为 OCR 文本
            sb.append(content);
        }
        return sb.toString().strip();
    }

    private String stripCodeFence(String content) {
        return content.replaceAll("(?s)^```(?:json)?\\s*", "").replaceAll("(?s)```$", "").trim();
    }

    private String sha256(byte[] bytes) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(bytes));
        } catch (Exception ex) {
            return null;
        }
    }

    private String shortMessage(Exception ex) {
        String msg = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
        return msg.length() > 200 ? msg.substring(0, 200) : msg;
    }

    private static final class ScoredDrug {
        private final Drug drug;
        private int score;
        private String hit;

        private ScoredDrug(Drug drug, int score, String hit) {
            this.drug = drug;
            this.score = score;
            this.hit = hit;
        }
    }
}
