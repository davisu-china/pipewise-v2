package com.pipewise.engine.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pipewise.engine.entity.NodeInstance;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface NodeInstanceMapper extends BaseMapper<NodeInstance> {

    @Select("SELECT * FROM wf_node_instance WHERE id = #{id} FOR UPDATE")
    NodeInstance selectForUpdate(@Param("id") Long id);

    @Select("SELECT COALESCE(MAX(seq), 0) FROM wf_node_instance WHERE instance_id = #{instanceId} AND node_id = #{nodeId}")
    int maxSeq(@Param("instanceId") String instanceId, @Param("nodeId") String nodeId);

    @Select("SELECT count(*) FROM wf_node_instance WHERE instance_id = #{instanceId} AND node_id = #{nodeId}")
    int countActivations(@Param("instanceId") String instanceId, @Param("nodeId") String nodeId);

    @Select("SELECT * FROM wf_node_instance WHERE instance_id = #{instanceId} AND status = 'COMPLETED' ORDER BY id")
    List<NodeInstance> listCompleted(@Param("instanceId") String instanceId);

    @Select("SELECT * FROM wf_node_instance WHERE instance_id = #{instanceId} ORDER BY id")
    List<NodeInstance> listByInstance(@Param("instanceId") String instanceId);
}
