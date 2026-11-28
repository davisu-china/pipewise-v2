package com.pipewise.engine.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pipewise.engine.entity.Token;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

public interface TokenMapper extends BaseMapper<Token> {

    @Select("SELECT * FROM wf_token WHERE id = #{id} FOR UPDATE")
    Token selectForUpdate(@Param("id") Long id);

    @Update("UPDATE wf_token SET status = 'CONSUMED', consumed_at = now() " +
            "WHERE instance_id = #{instanceId} AND status IN ('ACTIVE','WAITING')")
    int consumeAll(@Param("instanceId") String instanceId);

    @Update("UPDATE wf_token SET status = 'CONSUMED', consumed_at = now() " +
            "WHERE scope_id = #{scopeId} AND status IN ('ACTIVE','WAITING')")
    int consumeScope(@Param("scopeId") Long scopeId);

    @Select("SELECT count(*) FROM wf_token WHERE instance_id = #{instanceId} AND status IN ('ACTIVE','WAITING')")
    int countOpen(@Param("instanceId") String instanceId);
}
