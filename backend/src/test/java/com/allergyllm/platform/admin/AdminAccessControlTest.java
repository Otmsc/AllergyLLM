package com.allergyllm.platform.admin;

import com.allergyllm.platform.admin.dto.AdminStatsView;
import com.allergyllm.platform.mapper.SysUserMapper;
import com.allergyllm.platform.security.JwtAuthFilter;
import com.allergyllm.platform.security.JwtUtil;
import com.allergyllm.platform.security.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证 /api/admin/** 的访问控制：未登录 401、普通用户 403、管理员放行。
 */
@WebMvcTest(controllers = AdminStatsController.class)
@ContextConfiguration(classes = {AdminStatsController.class, SecurityConfig.class,
        JwtAuthFilter.class, JwtUtil.class,
        com.allergyllm.platform.security.RateLimitFilter.class, com.allergyllm.platform.security.RateLimitService.class})
@TestPropertySource(properties = {
        "app.jwt.secret=test-secret-key-with-at-least-32-characters-2026",
        "app.jwt.expire-hours=2"
})
class AdminAccessControlTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AdminStatsService statsService;

    @MockBean
    private SysUserMapper userMapper;

    @Test
    void anonymousShouldBeUnauthorized() throws Exception {
        mockMvc.perform(get("/api/admin/stats"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "USER")
    void normalUserShouldBeForbidden() throws Exception {
        mockMvc.perform(get("/api/admin/stats"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminShouldAccess() throws Exception {
        when(statsService.stats()).thenReturn(new AdminStatsView(12, 11, 8, 100, 56, 18, 4, 7, 2, 30, 9, 5, 3, 13));

        mockMvc.perform(get("/api/admin/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.userCount").value(12));
    }
}
