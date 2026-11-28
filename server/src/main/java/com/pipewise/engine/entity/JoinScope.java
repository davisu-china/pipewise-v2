package com.pipewise.engine.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("wf_join_scope")
public class JoinScope {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String instanceId;
    private String forkNodeId;
    private String joinNodeId;
    private Long parentScopeId;
    private Integer expected;
    private Integer arrived;
    private String status;
    private OffsetDateTime createdAt;
}
