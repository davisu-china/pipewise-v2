package com.pipewise.engine.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pipewise.engine.entity.Task;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

public interface TaskMapper extends BaseMapper<Task> {

    @Select("SELECT * FROM wf_task WHERE id = #{id} FOR UPDATE")
    Task selectForUpdate(@Param("id") Long id);

    @Update("""
            UPDATE wf_task SET status = 'COMPLETED', verdict = #{verdict}, comment = #{comment},
                   form_data = #{formData,jdbcType=OTHER,typeHandler=com.pipewise.common.mybatis.JsonbTypeHandler},
                   review = #{review}, version = version + 1, completed_at = now()
            WHERE id = #{id} AND status = 'CREATED' AND version = #{version}
            """)
    int completeCas(@Param("id") Long id, @Param("version") int version, @Param("verdict") String verdict,
                    @Param("comment") String comment, @Param("formData") com.fasterxml.jackson.databind.JsonNode formData, @Param("review") String review);

    @Update("UPDATE wf_task SET status = 'CANCELED' WHERE node_instance_id = #{nodeInstanceId} AND status = 'CREATED'")
    int cancelByNode(@Param("nodeInstanceId") Long nodeInstanceId);

    @Select("SELECT * FROM wf_task WHERE node_instance_id = #{nodeInstanceId} AND status = 'CREATED'")
    List<Task> openByNode(@Param("nodeInstanceId") Long nodeInstanceId);
}
