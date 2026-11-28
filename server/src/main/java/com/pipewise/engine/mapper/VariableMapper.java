package com.pipewise.engine.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.pipewise.engine.entity.Variable;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;

public interface VariableMapper extends BaseMapper<Variable> {

    @Insert("""
            INSERT INTO wf_variable (instance_id, name, value_json, updated_at)
            VALUES (#{instanceId}, #{name}, #{value,jdbcType=OTHER,typeHandler=com.pipewise.common.mybatis.JsonbTypeHandler}, now())
            ON CONFLICT (instance_id, name) DO UPDATE SET value_json = EXCLUDED.value_json, updated_at = now()
            """)
    int upsert(@Param("instanceId") String instanceId, @Param("name") String name, @Param("value") JsonNode value);
}
