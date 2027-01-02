package com.allergyllm.platform.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.allergyllm.platform.knowledge.Ingredient;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface IngredientMapper extends BaseMapper<Ingredient> {
}
