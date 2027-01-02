package com.allergyllm.platform.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.allergyllm.platform.llm.AiLlmUsage;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface AiLlmUsageMapper extends BaseMapper<AiLlmUsage> {
}
