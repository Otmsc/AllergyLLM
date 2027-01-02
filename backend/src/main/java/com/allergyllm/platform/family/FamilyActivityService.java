package com.allergyllm.platform.family;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.allergyllm.platform.common.PageView;
import com.allergyllm.platform.family.dto.FamilyActivityView;
import com.allergyllm.platform.mapper.FamilyActionLogMapper;
import com.allergyllm.platform.mapper.SysUserMapper;
import com.allergyllm.platform.user.SysUser;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 家庭照护操作日志：记录谁在何时对哪份档案做了哪些协同操作，供家属追溯。
 * 只写摘要，不保存健康内容之外的诊断或推断。
 */
@Service
public class FamilyActivityService {

    private static final int MAX_PAGE_SIZE = 50;
    private static final Set<String> CATEGORIES = Set.of(
            "ALLERGY", "MEDICATION", "REACTION", "PLAN", "SCREENING", "FAMILY", "PROFILE");

    private final FamilyActionLogMapper logMapper;
    private final SysUserMapper userMapper;

    public FamilyActivityService(FamilyActionLogMapper logMapper, SysUserMapper userMapper) {
        this.logMapper = logMapper;
        this.userMapper = userMapper;
    }

    public void record(Long profileId, Long operatorUserId, String actorRole, String actionType,
                       String targetType, Long targetId, String summary) {
        if (profileId == null || operatorUserId == null || actionType == null || targetType == null) {
            return;
        }
        FamilyActionLog log = new FamilyActionLog();
        log.setProfileId(profileId);
        log.setOperatorUserId(operatorUserId);
        log.setActorRole(normalizeRole(actorRole));
        log.setActionType(actionType);
        log.setTargetType(targetType);
        log.setTargetId(targetId);
        String text = summary == null || summary.isBlank() ? actionType : summary.trim();
        log.setSummary(text.length() > 255 ? text.substring(0, 255) : text);
        log.setCreatedAt(LocalDateTime.now());
        logMapper.insert(log);
    }

    public PageView<FamilyActivityView> list(Long profileId, String category, int page, int size) {
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        String normalizedCategory = category == null || category.isBlank()
                ? null : category.trim().toUpperCase(java.util.Locale.ROOT);
        if (normalizedCategory != null && !"ALL".equals(normalizedCategory)
                && !CATEGORIES.contains(normalizedCategory)) {
            normalizedCategory = null;
        }
        IPage<FamilyActionLog> result = logMapper.selectPage(new Page<>(pageNo, pageSize),
                Wrappers.<FamilyActionLog>lambdaQuery()
                        .eq(FamilyActionLog::getProfileId, profileId)
                        .likeRight(normalizedCategory != null && !"ALL".equals(normalizedCategory),
                                FamilyActionLog::getActionType, normalizedCategory)
                        .orderByDesc(FamilyActionLog::getCreatedAt)
                        .orderByDesc(FamilyActionLog::getLogId));
        List<FamilyActionLog> records = result.getRecords();
        Map<Long, String> names = loadUserNames(records);
        List<FamilyActivityView> items = records.stream()
                .map(row -> new FamilyActivityView(row.getLogId(), row.getProfileId(),
                        row.getOperatorUserId(), names.get(row.getOperatorUserId()),
                        row.getActorRole(), row.getActionType(), row.getTargetType(),
                        row.getTargetId(), row.getSummary(), row.getCreatedAt()))
                .toList();
        return new PageView<>(result.getTotal(), pageNo, pageSize, items);
    }

    private Map<Long, String> loadUserNames(List<FamilyActionLog> records) {
        if (records.isEmpty()) {
            return Map.of();
        }
        Set<Long> ids = records.stream().map(FamilyActionLog::getOperatorUserId)
                .collect(java.util.stream.Collectors.toSet());
        Map<Long, String> names = new HashMap<>();
        for (SysUser user : userMapper.selectBatchIds(ids)) {
            names.put(user.getUserId(), user.getUsername());
        }
        return names;
    }

    private String normalizeRole(String role) {
        if (role == null || role.isBlank()) {
            return "OWNER";
        }
        String normalized = role.trim().toUpperCase(java.util.Locale.ROOT);
        return Set.of("OWNER", "EDIT", "VIEW").contains(normalized) ? normalized : "OWNER";
    }
}
