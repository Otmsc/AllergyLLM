package com.allergyllm.platform.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.allergyllm.platform.agent.websearch.AiWebSearchUsage;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDate;

/**
 * 外部搜索配额：条件 UPDATE 保证并发下原子扣减、不超发。
 * ensureRow 幂等建计数行；incrementIfBelow 影响行数=1 表示扣减成功。
 */
@Mapper
public interface AiWebSearchUsageMapper extends BaseMapper<AiWebSearchUsage> {

    @Insert("INSERT IGNORE INTO ai_web_search_usage(user_id, usage_date, used_count) "
            + "VALUES(#{userId}, #{date}, 0)")
    int ensureRow(@Param("userId") long userId, @Param("date") LocalDate date);

    @Update("UPDATE ai_web_search_usage SET used_count = used_count + 1 "
            + "WHERE user_id = #{userId} AND usage_date = #{date} AND used_count < #{limit}")
    int incrementIfBelow(@Param("userId") long userId, @Param("date") LocalDate date,
                         @Param("limit") int limit);

    @Update("UPDATE ai_web_search_usage SET used_count = used_count - 1 "
            + "WHERE user_id = #{userId} AND usage_date = #{date} AND used_count > 0")
    int decrement(@Param("userId") long userId, @Param("date") LocalDate date);
}
