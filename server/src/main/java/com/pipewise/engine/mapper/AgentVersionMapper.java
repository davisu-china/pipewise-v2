package com.pipewise.engine.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pipewise.engine.entity.AgentVersion;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface AgentVersionMapper extends BaseMapper<AgentVersion> {

    @Select("""
            SELECT v.* FROM ai_agent_version v JOIN ai_agent a ON a.id = v.agent_id
            WHERE a.key = #{key} AND v.status IN ('PUBLISHED','DEPRECATED')
            ORDER BY v.version DESC LIMIT 1
            """)
    AgentVersion latestPublished(@Param("key") String key);

    @Select("""
            SELECT v.* FROM ai_agent_version v JOIN ai_agent a ON a.id = v.agent_id
            WHERE a.key = #{key} AND v.version = #{version}
            """)
    AgentVersion findByKeyAndVersion(@Param("key") String key, @Param("version") int version);
}
