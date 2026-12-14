package com.hnucm.allergy.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hnucm.allergy.conversation.AiConversationMessage;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface AiConversationMessageMapper extends BaseMapper<AiConversationMessage> {
}
