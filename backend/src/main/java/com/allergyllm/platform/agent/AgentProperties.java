package com.allergyllm.platform.agent;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Agent 调度安全配置：单次请求工具调用上限与单工具超时。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.agent")
public class AgentProperties {

    /** 单次用户请求最多允许的工具调用次数（防止恶意循环消耗资源）。 */
    private int maxToolCalls = 5;

    /** 单个工具最大执行时间（毫秒），超时按失败处理并审计。 */
    private long toolTimeoutMs = 3000;

    /** 通用知识兜底开关（v0.9.0）：关闭后 KNOWLEDGE_SEARCH 证据不足时维持拒答。 */
    private boolean generalKnowledgeEnabled = true;
}
