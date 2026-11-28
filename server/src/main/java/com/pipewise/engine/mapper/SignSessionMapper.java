package com.pipewise.engine.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pipewise.engine.entity.SignSession;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface SignSessionMapper extends BaseMapper<SignSession> {

    @Select("SELECT * FROM wf_sign_session WHERE id = #{id} FOR UPDATE")
    SignSession selectForUpdate(@Param("id") Long id);
}
