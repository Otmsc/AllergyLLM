package com.allergyllm.platform.agent.websearch;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 外部搜索每日配额计数行；userId=0 为全局计数。主键 (user_id, usage_date)。 */
@Data
@TableName("ai_web_search_usage")
public class AiWebSearchUsage {

    private Long userId;

    private LocalDate usageDate;

    private Integer usedCount;

    private LocalDateTime updatedAt;
}
