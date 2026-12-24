package com.hnucm.allergy.admin;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.hnucm.allergy.admin.dto.AdminStatsView;
import com.hnucm.allergy.knowledge.Drug;
import com.hnucm.allergy.knowledge.IngredientAllergen;
import com.hnucm.allergy.mapper.AllergenMapper;
import com.hnucm.allergy.mapper.DrugMapper;
import com.hnucm.allergy.mapper.IngredientAllergenMapper;
import com.hnucm.allergy.mapper.IngredientMapper;
import com.hnucm.allergy.mapper.ScreeningRecordMapper;
import com.hnucm.allergy.mapper.SysUserMapper;
import com.hnucm.allergy.mapper.UserProfileMapper;
import com.hnucm.allergy.screening.ScreeningRecord;
import com.hnucm.allergy.user.SysUser;
import org.springframework.stereotype.Service;

/**
 * 管理端概览统计。统计口径全部直接取自数据库当前值，与列表页展示一致。
 */
@Service
public class AdminStatsService {

    private final SysUserMapper userMapper;
    private final UserProfileMapper profileMapper;
    private final DrugMapper drugMapper;
    private final IngredientMapper ingredientMapper;
    private final AllergenMapper allergenMapper;
    private final IngredientAllergenMapper ingredientAllergenMapper;
    private final ScreeningRecordMapper screeningRecordMapper;

    public AdminStatsService(SysUserMapper userMapper, UserProfileMapper profileMapper,
                             DrugMapper drugMapper, IngredientMapper ingredientMapper,
                             AllergenMapper allergenMapper,
                             IngredientAllergenMapper ingredientAllergenMapper,
                             ScreeningRecordMapper screeningRecordMapper) {
        this.userMapper = userMapper;
        this.profileMapper = profileMapper;
        this.drugMapper = drugMapper;
        this.ingredientMapper = ingredientMapper;
        this.allergenMapper = allergenMapper;
        this.ingredientAllergenMapper = ingredientAllergenMapper;
        this.screeningRecordMapper = screeningRecordMapper;
    }

    public AdminStatsView stats() {
        long userCount = userMapper.selectCount(null);
        long activeUserCount = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getAccountStatus, 1));
        long profileCount = profileMapper.selectCount(null);
        long drugCount = drugMapper.selectCount(Wrappers.<Drug>query()
                .eq("drug_status", 1)
                .isNotNull("image_url")
                .apply("TRIM(image_url) <> ''")
                .apply("image_url NOT LIKE '%placeholder%'"));
        long ingredientCount = ingredientMapper.selectCount(null);
        long allergenCount = allergenMapper.selectCount(null);
        long pendingRuleCount = ingredientAllergenMapper.selectCount(
                Wrappers.<IngredientAllergen>lambdaQuery()
                        .eq(IngredientAllergen::getReviewStatus, "PENDING"));
        long approvedRuleCount = ingredientAllergenMapper.selectCount(
                Wrappers.<IngredientAllergen>lambdaQuery()
                        .eq(IngredientAllergen::getReviewStatus, "APPROVED"));
        long rejectedRuleCount = ingredientAllergenMapper.selectCount(
                Wrappers.<IngredientAllergen>lambdaQuery()
                        .eq(IngredientAllergen::getReviewStatus, "REJECTED"));
        long screeningCount = screeningRecordMapper.selectCount(null);
        long highRiskCount = countScreeningsByRisk("HIGH");
        long mediumRiskCount = countScreeningsByRisk("MEDIUM");
        long lowRiskCount = countScreeningsByRisk("LOW");
        long unknownRiskCount = countScreeningsByRisk("UNKNOWN");
        return new AdminStatsView(userCount, activeUserCount, profileCount, drugCount,
                ingredientCount, allergenCount, pendingRuleCount, approvedRuleCount, rejectedRuleCount,
                screeningCount, highRiskCount, mediumRiskCount, lowRiskCount, unknownRiskCount);
    }

    private long countScreeningsByRisk(String riskLevel) {
        return screeningRecordMapper.selectCount(Wrappers.<ScreeningRecord>lambdaQuery()
                .eq(ScreeningRecord::getRiskLevel, riskLevel));
    }
}
