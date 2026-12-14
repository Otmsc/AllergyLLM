package com.hnucm.allergy.admin;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hnucm.allergy.admin.dto.AdminUserView;
import com.hnucm.allergy.common.BizException;
import com.hnucm.allergy.common.ErrorCode;
import com.hnucm.allergy.common.PageView;
import com.hnucm.allergy.mapper.SysUserMapper;
import com.hnucm.allergy.user.SysUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 管理端用户管理：分页查询与启用/停用。
 */
@Service
public class AdminUserService {

    private static final int MAX_PAGE_SIZE = 50;

    private final SysUserMapper userMapper;

    public AdminUserService(SysUserMapper userMapper) {
        this.userMapper = userMapper;
    }

    public PageView<AdminUserView> list(String keyword, String roleCode, Integer accountStatus,
                                        int page, int size) {
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        String kw = keyword == null ? "" : keyword.trim();

        LambdaQueryWrapper<SysUser> wrapper = Wrappers.<SysUser>lambdaQuery()
                .eq(roleCode != null && !roleCode.isBlank(), SysUser::getRoleCode,
                        roleCode == null ? null : roleCode.trim().toUpperCase(java.util.Locale.ROOT))
                .eq(accountStatus != null, SysUser::getAccountStatus, accountStatus)
                .and(!kw.isEmpty(), w -> w.like(SysUser::getUsername, kw)
                        .or().like(SysUser::getPhone, kw)
                        .or().like(SysUser::getEmail, kw))
                .orderByAsc(SysUser::getUserId);

        IPage<SysUser> result = userMapper.selectPage(new Page<>(pageNo, pageSize), wrapper);
        List<AdminUserView> items = result.getRecords().stream()
                .map(AdminUserView::from)
                .toList();
        return new PageView<>(result.getTotal(), pageNo, pageSize, items);
    }

    @Transactional
    public AdminUserView updateStatus(Long operatorUserId, Long targetUserId, Integer accountStatus) {
        if (accountStatus == null || (accountStatus != 0 && accountStatus != 1)) {
            throw new BizException(ErrorCode.VALIDATION, "accountStatus 只能为 0 或 1");
        }
        SysUser target = userMapper.selectById(targetUserId);
        if (target == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        if (accountStatus == 0) {
            if (targetUserId.equals(operatorUserId)) {
                throw new BizException(ErrorCode.VALIDATION, "不能停用当前登录账号");
            }
            if ("ADMIN".equals(target.getRoleCode())) {
                long remainingAdmins = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
                        .eq(SysUser::getRoleCode, "ADMIN")
                        .eq(SysUser::getAccountStatus, 1)
                        .ne(SysUser::getUserId, targetUserId));
                if (remainingAdmins == 0) {
                    throw new BizException(ErrorCode.VALIDATION, "至少保留一个启用的管理员账号");
                }
            }
        }
        SysUser update = new SysUser();
        update.setUserId(targetUserId);
        update.setAccountStatus(accountStatus);
        userMapper.updateById(update);
        target.setAccountStatus(accountStatus);
        return AdminUserView.from(target);
    }
}
