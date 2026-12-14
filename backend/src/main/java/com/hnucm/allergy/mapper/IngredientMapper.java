package com.hnucm.allergy.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hnucm.allergy.knowledge.Ingredient;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface IngredientMapper extends BaseMapper<Ingredient> {
}
