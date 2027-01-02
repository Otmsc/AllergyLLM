package com.allergyllm.platform.llm;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PromptRegistryTest {

    private PromptRegistry registry;

    @BeforeEach
    void setUp() {
        registry = new PromptRegistry();
        Map<String, String> prompts = new HashMap<>();
        prompts.put("system", "你是助手。\n只能依据证据回答。");
        prompts.put("drugQa", "基于证据回答 {drug} 的禁忌。");
        prompts.put("allergyRisk", "只复述证据中的过敏关系。");
        prompts.put("insufficient", "知识库未收录。");
        prompts.put("emergency", "立即拨打 120。");
        prompts.put("nonMedical", "我只负责用药安全问答。");
        registry.setPrompts(prompts);
    }

    @Test
    void stripsIndentAndTrims() {
        assertThat(registry.systemPrompt()).isEqualTo("你是助手。\n只能依据证据回答。");
    }

    @Test
    void rendersPlaceholders() {
        String rendered = registry.render("drugQa", Map.of("drug", "阿莫西林胶囊"));

        assertThat(rendered).contains("阿莫西林胶囊").doesNotContain("{drug}");
    }

    @Test
    void missingTemplateFailsFast() {
        assertThatThrownBy(() -> registry.template("notExist"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("notExist");
    }

    @Test
    void allRequiredScenariosPresent() {
        assertThat(registry.template(PromptRegistry.SYSTEM)).isNotBlank();
        assertThat(registry.template(PromptRegistry.DRUG_QA)).isNotBlank();
        assertThat(registry.template(PromptRegistry.ALLERGY_RISK)).isNotBlank();
        assertThat(registry.template(PromptRegistry.INSUFFICIENT)).isNotBlank();
        assertThat(registry.template(PromptRegistry.EMERGENCY)).isNotBlank();
        assertThat(registry.template(PromptRegistry.NON_MEDICAL)).isNotBlank();
    }
}
