package com.pipewise.engine.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pipewise.engine.entity.Instance;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface InstanceMapper extends BaseMapper<Instance> {

    @Select("SELECT * FROM wf_instance WHERE id = #{id} FOR UPDATE")
    Instance selectForUpdate(@Param("id") String id);
}
