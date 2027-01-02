package com.allergyllm.platform.conversation;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("ai_conversation_message")
public class AiConversationMessage {

    @TableId(value = "message_id", type = IdType.AUTO)
    private Long messageId;

    private Long conversationId;

    private String role;

    private String content;

    /** DEC-108：模型思考过程（reasoning_content），前端默认收起、可点击展开 */
    private String reasoningContent;

    private String citationsJson;

    private String relatedDrugsJson;

    private String riskResultJson;

    private String riskDetailsJson;

    private String evidenceJson;

    private String toolCallsJson;

    private String warning;

    private String evidenceStatus;

    private String llmProvider;

    private String llmModel;

    private Integer fallback;

    /** 回答来源：RULE_ENGINE / KNOWLEDGE_BASE / LLM_GENERAL / LOCAL_TEMPLATE / EXTERNAL_AUGMENTED。 */
    private String answerSource;

    /** DEC-106：症状追问卡片（问题组 + 轮次），JSON */
    private String clarifyJson;

    private Integer tokenCount;

    private Integer recordStatus;

    private LocalDateTime createdAt;
}
