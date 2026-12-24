package com.hnucm.allergy.admin;

import com.hnucm.allergy.admin.dto.AdminStatsView;
import com.hnucm.allergy.mapper.AllergenMapper;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.hnucm.allergy.mapper.DrugMapper;
import com.hnucm.allergy.mapper.IngredientAllergenMapper;
import com.hnucm.allergy.mapper.IngredientMapper;
import com.hnucm.allergy.mapper.ScreeningRecordMapper;
import com.hnucm.allergy.mapper.SysUserMapper;
import com.hnucm.allergy.mapper.UserProfileMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminStatsServiceTest {

    @Mock(lenient = true) private SysUserMapper userMapper;
    @Mock(lenient = true) private UserProfileMapper profileMapper;
    @Mock(lenient = true) private DrugMapper drugMapper;
    @Mock(lenient = true) private IngredientMapper ingredientMapper;
    @Mock(lenient = true) private AllergenMapper allergenMapper;
    @Mock(lenient = true) private IngredientAllergenMapper ingredientAllergenMapper;
    @Mock(lenient = true) private ScreeningRecordMapper screeningRecordMapper;

    private AdminStatsService service;

    @BeforeEach
    void setUp() {
        service = new AdminStatsService(userMapper, profileMapper, drugMapper, ingredientMapper,
                allergenMapper, ingredientAllergenMapper, screeningRecordMapper);
    }

    @Test
    void shouldAggregateCountsFromDatabase() {
        when(userMapper.selectCount(isNull())).thenReturn(12L);
        when(userMapper.selectCount(any(Wrapper.class))).thenReturn(11L);
        when(profileMapper.selectCount(isNull())).thenReturn(8L);
        when(drugMapper.selectCount(any(Wrapper.class))).thenReturn(100L);
        when(ingredientMapper.selectCount(isNull())).thenReturn(56L);
        when(allergenMapper.selectCount(isNull())).thenReturn(18L);
        when(ingredientAllergenMapper.selectCount(any(Wrapper.class))).thenReturn(4L, 7L, 2L);
        when(screeningRecordMapper.selectCount(isNull())).thenReturn(30L);
        when(screeningRecordMapper.selectCount(any(Wrapper.class))).thenReturn(9L, 5L, 3L, 13L);

        AdminStatsView stats = service.stats();

        assertThat(stats.userCount()).isEqualTo(12);
        assertThat(stats.activeUserCount()).isEqualTo(11);
        assertThat(stats.profileCount()).isEqualTo(8);
        assertThat(stats.drugCount()).isEqualTo(100);
        assertThat(stats.ingredientCount()).isEqualTo(56);
        assertThat(stats.allergenCount()).isEqualTo(18);
        assertThat(stats.pendingRuleCount()).isEqualTo(4);
        assertThat(stats.approvedRuleCount()).isEqualTo(7);
        assertThat(stats.rejectedRuleCount()).isEqualTo(2);
        assertThat(stats.screeningCount()).isEqualTo(30);
        assertThat(stats.highRiskScreeningCount()).isEqualTo(9);
        assertThat(stats.mediumRiskScreeningCount()).isEqualTo(5);
        assertThat(stats.lowRiskScreeningCount()).isEqualTo(3);
        assertThat(stats.unknownRiskScreeningCount()).isEqualTo(13);
    }
}
