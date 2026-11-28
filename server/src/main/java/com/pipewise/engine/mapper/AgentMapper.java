package com.pipewise.engine.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pipewise.engine.entity.Agent;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface AgentMapper extends BaseMapper<Agent> {

    @Select("SELECT * FROM ai_agent WHERE key = #{key}")
    Agent findByKey(@Param("key") String key);
}
