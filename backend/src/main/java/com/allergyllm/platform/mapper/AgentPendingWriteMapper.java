package com.allergyllm.platform.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.allergyllm.platform.agent.AgentPendingWrite;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface AgentPendingWriteMapper extends BaseMapper<AgentPendingWrite> {
}
