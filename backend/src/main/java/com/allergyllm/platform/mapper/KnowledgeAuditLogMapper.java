package com.allergyllm.platform.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.allergyllm.platform.admin.KnowledgeAuditLog;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface KnowledgeAuditLogMapper extends BaseMapper<KnowledgeAuditLog> {
}
