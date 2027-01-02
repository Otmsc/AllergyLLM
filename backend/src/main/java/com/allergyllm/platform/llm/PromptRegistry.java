package com.allergyllm.platform.llm;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * Prompt 独立管理：模板集中在 resources/prompts.yml，代码只按名称取用并做占位符替换。
 * 修改措辞不需要改业务代码；新增场景只需加一个模板名。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app")
public class PromptRegistry {

    public static final String SYSTEM = "system";
    public static final String DRUG_QA = "drugQa";
    public static final String ALLERGY_RISK = "allergyRisk";
    public static final String INSUFFICIENT = "insufficient";
    public static final String EMERGENCY = "emergency";
    public static final String NON_MEDICAL = "nonMedical";
    public static final String AGENT = "agent";
    public static final String GENERAL_KNOWLEDGE = "generalKnowledge";

    private Map<String, String> prompts = new HashMap<>();

    public String template(String name) {
        String template = prompts.get(name);
        if (template == null || template.isBlank()) {
            throw new IllegalStateException("缺少 Prompt 模板：" + name);
        }
        return template.stripIndent().trim();
    }

    public String systemPrompt() {
        return template(SYSTEM);
    }

    /** 按 {key} 占位符渲染模板。 */
    public String render(String name, Map<String, String> variables) {
        String text = template(name);
        for (Map.Entry<String, String> entry : variables.entrySet()) {
            text = text.replace("{" + entry.getKey() + "}", entry.getValue() == null ? "" : entry.getValue());
        }
        return text;
    }
}
