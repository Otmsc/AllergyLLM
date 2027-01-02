package com.allergyllm.platform.screening;

import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.knowledge.IngredientAllergen;
import com.allergyllm.platform.knowledge.KnowledgeSource;
import com.allergyllm.platform.mapper.IngredientAllergenMapper;
import com.allergyllm.platform.mapper.IngredientSourceMapper;
import com.allergyllm.platform.mapper.KnowledgeSourceMapper;
import com.allergyllm.platform.mapper.ScreeningDetailMapper;
import com.allergyllm.platform.mapper.ScreeningRecordMapper;
import com.allergyllm.platform.mapper.SysUserMapper;
import com.allergyllm.platform.profile.ProfileService;
import com.allergyllm.platform.profile.dto.ProfileView;
import com.allergyllm.platform.screening.dto.ScreeningEvidenceView;
import com.allergyllm.platform.user.SysUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/** 统一证据包（DEC-103）：快照回退、数据缺口标注与归属校验。 */
@ExtendWith(MockitoExtension.class)
class ScreeningEvidenceServiceTest {

    @Mock
    ScreeningRecordMapper recordMapper;
    @Mock
    ScreeningDetailMapper detailMapper;
    @Mock
    IngredientAllergenMapper ruleMapper;
    @Mock
    KnowledgeSourceMapper sourceMapper;
    @Mock
    IngredientSourceMapper ingredientSourceMapper;
    @Mock
    SysUserMapper userMapper;
    @Mock
    ProfileService profileService;

    ScreeningEvidenceService service;

    @BeforeEach
    void setUp() {
        service = new ScreeningEvidenceService(recordMapper, detailMapper, ruleMapper, sourceMapper,
                ingredientSourceMapper, userMapper, profileService);
        lenient().when(profileService.get(any(), any()))
                .thenReturn(new ProfileView(3L, 7L, "本人", "SELF", null, 1, 1, "OWNER"));
    }

    private ScreeningRecord record(String matchStatus) {
        ScreeningRecord r = new ScreeningRecord();
        r.setScreeningId(30L);
        r.setProfileId(3L);
        r.setOperatorUserId(7L);
        r.setDrugNameSnapshot("阿莫西林胶囊");
        r.setInputDrugName("阿莫西林");
        r.setMatchStatus(matchStatus);
        r.setRiskLevel("HIGH");
        r.setResultSummary("检出 1 项命中");
        r.setMatchedCount(1);
        r.setCreatedAt(LocalDateTime.now());
        return r;
    }

    @Test
    void 记录不存在时返回404() {
        when(recordMapper.selectById(30L)).thenReturn(null);
        assertThatThrownBy(() -> service.get(7L, 30L)).isInstanceOf(BizException.class);
    }

    @Test
    void 历史快照无证据字段时回退当前规则并标注缺口() {
        when(recordMapper.selectById(30L)).thenReturn(record("MATCHED"));
        ScreeningDetail d = new ScreeningDetail();
        d.setDetailId(1L);
        d.setScreeningId(30L);
        d.setIngredientId(11L);
        d.setRelationId(101L);
        d.setIngredientNameSnapshot("阿莫西林");
        d.setIngredientRoleSnapshot("ACTIVE");
        d.setAllergenNameSnapshot("青霉素类");
        d.setAllergyRecordSnapshot("青霉素过敏");
        d.setMatchType("DIRECT");
        d.setReason("直接对应");
        d.setSourceId(5L);
        when(detailMapper.selectList(any())).thenReturn(List.of(d));

        IngredientAllergen rule = new IngredientAllergen();
        rule.setRelationId(101L);
        rule.setIngredientId(11L);
        rule.setSourceId(5L);
        rule.setRiskLevel("HIGH");
        rule.setReviewStatus("APPROVED");
        rule.setReviewedBy(1L);
        rule.setReviewedAt(LocalDateTime.now());
        lenient().when(ruleMapper.selectBatchIds(any())).thenReturn(List.of(rule));

        KnowledgeSource src = new KnowledgeSource();
        src.setSourceId(5L);
        src.setSourceName("阿莫西林胶囊说明书");
        src.setSourceType("LABEL");
        lenient().when(sourceMapper.selectBatchIds(any())).thenReturn(List.of(src));
        when(ingredientSourceMapper.selectCount(any())).thenReturn(0L);
        SysUser admin = new SysUser();
        admin.setUsername("admin");
        lenient().when(userMapper.selectById(1L)).thenReturn(admin);

        ScreeningEvidenceView view = service.get(7L, 30L);

        assertThat(view.items()).hasSize(1);
        ScreeningEvidenceView.DetailItem item = view.items().get(0);
        // 快照为空 → 回退到当前规则（此规则亦无证据）→ 产生缺口
        assertThat(item.sourceName()).isEqualTo("阿莫西林胶囊说明书");
        assertThat(item.sourceVerifiedStatus()).isEqualTo("UNVERIFIED");
        assertThat(item.formal()).isFalse();
        assertThat(item.reviewedByName()).isEqualTo("admin");
        assertThat(view.gaps()).extracting(ScreeningEvidenceView.Gap::code)
                .contains("SOURCE_UNVERIFIED", "EVIDENCE_QUOTE_MISSING", "EVIDENCE_LOCATOR_MISSING", "EVIDENCE_LEVEL_MISSING");
        assertThat(view.gaps()).noneMatch(g -> g.code().equals("NOT_MATCHED"));
        assertThat(view.generatedBy()).isEqualTo("RULE_ENGINE");
        assertThat(view.disclaimer()).contains("不构成诊断");
    }

    @Test
    void 快照证据齐全且来源已核验时无缺口且为正式结论() {
        when(recordMapper.selectById(30L)).thenReturn(record("MATCHED"));
        ScreeningDetail d = new ScreeningDetail();
        d.setDetailId(1L);
        d.setScreeningId(30L);
        d.setIngredientId(11L);
        d.setRelationId(101L);
        d.setIngredientNameSnapshot("阿莫西林");
        d.setAllergenNameSnapshot("青霉素类");
        d.setMatchType("DIRECT");
        d.setSourceId(5L);
        d.setEvidenceLevelSnapshot("A");
        d.setEvidenceQuoteSnapshot("对青霉素类过敏者禁用。");
        d.setEvidenceLocatorSnapshot("说明书【禁忌】");
        when(detailMapper.selectList(any())).thenReturn(List.of(d));

        IngredientAllergen rule = new IngredientAllergen();
        rule.setRelationId(101L);
        rule.setIngredientId(11L);
        rule.setSourceId(5L);
        rule.setRiskLevel("HIGH");
        rule.setReviewStatus("APPROVED");
        lenient().when(ruleMapper.selectBatchIds(any())).thenReturn(List.of(rule));

        KnowledgeSource src = new KnowledgeSource();
        src.setSourceId(5L);
        src.setSourceName("阿莫西林胶囊说明书");
        lenient().when(sourceMapper.selectBatchIds(any())).thenReturn(List.of(src));
        when(ingredientSourceMapper.selectCount(any())).thenReturn(1L);

        ScreeningEvidenceView view = service.get(7L, 30L);

        assertThat(view.gaps()).isEmpty();
        assertThat(view.items().get(0).formal()).isTrue();
        assertThat(view.items().get(0).sourceVerifiedStatus()).isEqualTo("VERIFIED");
        assertThat(view.items().get(0).evidenceQuote()).isEqualTo("对青霉素类过敏者禁用。");
        assertThat(view.items().get(0).evidenceLevel()).isEqualTo("A");
    }

    @Test
    void 未命中时标注NOT_MATCHED缺口() {
        when(recordMapper.selectById(30L)).thenReturn(record("UNMATCHED"));
        when(detailMapper.selectList(any())).thenReturn(List.of());

        ScreeningEvidenceView view = service.get(7L, 30L);

        assertThat(view.items()).isEmpty();
        assertThat(view.gaps()).extracting(ScreeningEvidenceView.Gap::code).contains("NOT_MATCHED");
        assertThat(view.gaps()).anyMatch(g -> g.message().contains("未命中不代表确认安全"));
    }
}
