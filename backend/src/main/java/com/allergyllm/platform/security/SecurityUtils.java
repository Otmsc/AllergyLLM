package com.allergyllm.platform.security;

import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static AuthUser currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof AuthUser user)) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        return user;
    }
}
