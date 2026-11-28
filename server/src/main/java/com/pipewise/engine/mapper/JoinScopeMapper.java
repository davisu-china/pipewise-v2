package com.pipewise.engine.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pipewise.engine.entity.JoinScope;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface JoinScopeMapper extends BaseMapper<JoinScope> {

    @Select("SELECT * FROM wf_join_scope WHERE id = #{id} FOR UPDATE")
    JoinScope selectForUpdate(@Param("id") Long id);
}
