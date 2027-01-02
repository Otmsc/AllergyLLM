package com.allergyllm.platform.admin;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.allergyllm.platform.knowledge.IngredientAllergen;
import com.allergyllm.platform.knowledge.KnowledgeSource;
import com.allergyllm.platform.knowledge.RuleAiPreReview;
import com.allergyllm.platform.llm.LlmReply;
import com.allergyllm.platform.llm.LlmService;
import com.allergyllm.platform.mapper.AllergenMapper;
import com.allergyllm.platform.mapper.IngredientAllergenMapper;
import com.allergyllm.platform.mapper.IngredientMapper;
import com.allergyllm.platform.mapper.IngredientSourceMapper;
import com.allergyllm.platform.mapper.KnowledgeAuditLogMapper;
import com.allergyllm.platform.mapper.KnowledgeSourceMapper;
import com.allergyllm.platform.mapper.RuleAiPreReviewMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 规则 AI 预审（DEC-103）：确定性检查、LLM 解析、人工审核门禁与强制人工留痕。 */
@ExtendWith(MockitoExtension.class)
class RuleAiPreReviewServiceTest {

    @Mock
    RuleAiPreReviewMapper preReviewMapper;
    @Mock
    IngredientAllergenMapper ingredientAllergenMapper;
    @Mock
    IngredientMapper ingredientMapper;
    @Mock
    AllergenMapper allergenMapper;
    @Mock
    KnowledgeSourceMapper knowledgeSourceMapper;
    @Mock
    IngredientSourceMapper ingredientSourceMapper;
    @Mock
    KnowledgeAuditLogMapper auditLogMapper;
    @Mock
    LlmService llmService;

    RuleAiPreReviewService service;

    @BeforeEach
    void setUp() {
        service = new RuleAiPreReviewService(preReviewMapper, ingredientAllergenMapper, ingredientMapper,
                allergenMapper, knowledgeSourceMapper, ingredientSourceMapper, auditLogMapper, llmService,
                new ObjectMapper());
    }

    @AfterEach
    void tearDown() {
        service.shutdown();
    }

    private IngredientAllergen rule() {
        IngredientAllergen r = new IngredientAllergen();
        r.setRelationId(1L);
        r.setIngredientId(11L);
        r.setAllergenId(22L);
        r.setSourceId(5L);
        r.setMatchType("DIRECT");
        r.setRiskLevel("HIGH");
        r.setMatchBasis("说明书禁忌明确：对青霉素类过敏者禁用本品。");
        r.setEvidenceLevel("A");
        r.setEvidenceQuote("对青霉素类过敏者禁用。");
        r.setEvidenceLocator("说明书【禁忌】");
        r.setReviewStatus("PENDING");
        return r;
    }

    private RuleAiPreReview rec(String status) {
        RuleAiPreReview r = new RuleAiPreReview();
        r.setRelationId(1L);
        r.setAiStatus(status);
        return r;
    }

    private void stubRuleContext() {
        when(preReviewMapper.selectOne(any())).thenReturn(rec("QUEUED"));
        when(ingredientAllergenMapper.selectById(1L)).thenReturn(rule());
        KnowledgeSource src = new KnowledgeSource();
        src.setSourceId(5L);
        src.setSourceName("阿莫西林胶囊说明书");
        src.setSourceType("LABEL");
        src.setPublisher("国家药监局");
        src.setDocumentTitle("阿莫西林胶囊");
        src.setDocumentNo("国药准字H20051234");
        src.setSourceUrl("https://example.com/label");
        when(knowledgeSourceMapper.selectById(5L)).thenReturn(src);
        lenient().when(ingredientSourceMapper.selectCount(any())).thenReturn(1L);
        lenient().when(ingredientAllergenMapper.selectCount(any())).thenReturn(0L);
    }

    @Test
    void AI完成前不可人工审核_返回PENDING() {
        when(preReviewMapper.selectOne(any())).thenReturn(rec("RUNNING"));
        assertThatThrownBy(() -> service.assertCanHumanReview(1L, 1L, false, null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("AI_PRE_REVIEW_PENDING");
    }

    @Test
    void 无预审记录时入队并要求先预审() {
        when(preReviewMapper.selectOne(any())).thenReturn(null);
        when(ingredientAllergenMapper.selectById(1L)).thenReturn(rule());
        assertThatThrownBy(() -> service.assertCanHumanReview(1L, 1L, false, null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("AI_PRE_REVIEW_REQUIRED");
    }

    @Test
    void AI完成后返回记录允许人工审核() {
        RuleAiPreReview done = rec("DONE");
        when(preReviewMapper.selectOne(any())).thenReturn(done);
        RuleAiPreReview out = service.assertCanHumanReview(1L, 1L, false, null);
        assertThat(out).isSameAs(done);
    }

    @Test
    void AI失败时强制人工必须带原因并留痕() {
        RuleAiPreReview failed = rec("FAILED");
        when(preReviewMapper.selectOne(any())).thenReturn(failed);
        assertThatThrownBy(() -> service.assertCanHumanReview(1L, 1L, true, "  "))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("AI_PRE_REVIEW_FORCE_REASON_REQUIRED");
        assertThatThrownBy(() -> service.assertCanHumanReview(1L, 1L, false, "x"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("AI_PRE_REVIEW_FAILED");

        RuleAiPreReview out = service.assertCanHumanReview(1L, 1L, true, "AI 服务不可用，已人工核对说明书");
        assertThat(out.getForcedBy()).isEqualTo(1L);
        assertThat(out.getForcedReason()).isEqualTo("AI 服务不可用，已人工核对说明书");
        verify(preReviewMapper).updateById(failed);
    }

    @Test
    void 证据齐全且LLM返回PASS时结论为DONE_PASS() {
        stubRuleContext();
        when(llmService.available()).thenReturn(true);
        when(llmService.model()).thenReturn("deepseek-chat");
        when(llmService.chat(any())).thenReturn(new LlmReply(
                "{\"decision\":\"PASS\",\"confidence\":0.9,\"summary\":\"证据齐全\",\"findings\":[]}", "stop", "deepseek-chat"));

        RuleAiPreReview out = service.runPreReview(1L, 1L);

        assertThat(out.getAiStatus()).isEqualTo("DONE");
        assertThat(out.getDecision()).isEqualTo("PASS");
        assertThat(out.getConfidence()).isEqualByComparingTo("0.90");
        assertThat(out.getSummary()).isEqualTo("证据齐全");
        assertThat(out.getPromptVersion()).isEqualTo("AI_PRE_REVIEW_V1");
    }

    @Test
    void 确定性检查有HIGH时LLM的PASS被降级为FLAG() {
        stubRuleContext();
        when(ingredientSourceMapper.selectCount(any())).thenReturn(0L); // 来源未核验 → HIGH
        when(llmService.available()).thenReturn(true);
        when(llmService.model()).thenReturn("deepseek-chat");
        when(llmService.chat(any())).thenReturn(new LlmReply(
                "{\"decision\":\"PASS\",\"confidence\":0.8,\"summary\":\"ok\",\"findings\":[]}", "stop", "deepseek-chat"));

        RuleAiPreReview out = service.runPreReview(1L, 1L);

        assertThat(out.getAiStatus()).isEqualTo("DONE");
        assertThat(out.getDecision()).isEqualTo("FLAG");
        assertThat(out.getFindingsJson()).contains("SOURCE_UNVERIFIED");
    }

    @Test
    void LLM不可用时标记FAILED且不改规则状态() {
        stubRuleContext();
        when(llmService.available()).thenReturn(false);

        RuleAiPreReview out = service.runPreReview(1L, 1L);

        assertThat(out.getAiStatus()).isEqualTo("FAILED");
        assertThat(out.getDecision()).isNull();
        assertThat(out.getErrorMessage()).contains("未配置 LLM");
        ArgumentCaptor<IngredientAllergen> untouched = ArgumentCaptor.forClass(IngredientAllergen.class);
        verify(ingredientAllergenMapper, never()).updateById(untouched.capture());
    }

    @Test
    void 审核状态查询无记录时返回null() {
        when(preReviewMapper.selectOne(any())).thenReturn(null);
        assertThat(service.getView(1L)).isNull();
    }
}
