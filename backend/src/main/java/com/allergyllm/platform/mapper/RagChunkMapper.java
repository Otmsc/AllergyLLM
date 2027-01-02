package com.allergyllm.platform.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.allergyllm.platform.rag.RagChunk;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface RagChunkMapper extends BaseMapper<RagChunk> {
}
