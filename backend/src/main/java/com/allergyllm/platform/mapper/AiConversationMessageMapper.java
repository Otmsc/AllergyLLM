package com.allergyllm.platform.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.allergyllm.platform.conversation.AiConversationMessage;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface AiConversationMessageMapper extends BaseMapper<AiConversationMessage> {
}
