package com.allergyllm.platform.admin;

import com.allergyllm.platform.agent.AdminConversationController;
import com.allergyllm.platform.agent.AdminConversationService;
import com.allergyllm.platform.agent.AiAuditCleanupService;
import com.allergyllm.platform.agent.AiStatsService;
import com.allergyllm.platform.common.PageView;
import com.allergyllm.platform.mapper.SysUserMapper;
import com.allergyllm.platform.security.JwtAuthFilter;
import com.allergyllm.platform.security.JwtUtil;
import com.allergyllm.platform.security.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证管理端 AI 对话审计接口的访问控制：未登录 401、普通用户 403、管理员放行。
 */
@WebMvcTest(controllers = AdminConversationController.class)
@ContextConfiguration(classes = {AdminConversationController.class, SecurityConfig.class,
        JwtAuthFilter.class, JwtUtil.class,
        com.allergyllm.platform.security.RateLimitFilter.class, com.allergyllm.platform.security.RateLimitService.class})
@TestPropertySource(properties = {
        "app.jwt.secret=test-secret-key-with-at-least-32-characters-2026",
        "app.jwt.expire-hours=2"
})
class AdminConversationAccessControlTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AdminConversationService conversationService;

    @MockBean
    private AiAuditCleanupService cleanupService;

    @MockBean
    private AiStatsService statsService;

    @MockBean
    private SysUserMapper userMapper;

    @Test
    void anonymousShouldBeUnauthorized() throws Exception {
        mockMvc.perform(get("/api/admin/ai/conversations"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "USER")
    void normalUserShouldBeForbidden() throws Exception {
        mockMvc.perform(get("/api/admin/ai/conversations"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/ai/cleanup"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/ai/stats"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminShouldAccess() throws Exception {
        when(conversationService.list(any(), any(), anyInt(), anyInt()))
                .thenReturn(new PageView<>(0, 1, 20, List.of()));

        mockMvc.perform(get("/api/admin/ai/conversations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(0));
    }

    @Test
    void statsEndpointIsAdminOnly() throws Exception {
        mockMvc.perform(get("/api/admin/ai/stats"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminShouldReadStats() throws Exception {
        when(statsService.stats(anyInt())).thenReturn(new AiStatsService.StatsView(7,
                java.time.LocalDateTime.now().minusDays(7),
                new AiStatsService.ToolStats(0, 0, 0, 0, 0.0, 0.0, List.of()),
                new AiStatsService.CompletionStats(0, 0, 0.0),
                new AiStatsService.LlmStats(0, 0, 0, 0, 0.0, null, null, null, null, List.of())));

        mockMvc.perform(get("/api/admin/ai/stats").param("days", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.days").value(7));
    }
}
