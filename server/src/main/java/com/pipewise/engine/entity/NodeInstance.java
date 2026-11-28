package com.pipewise.engine.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("wf_node_instance")
public class NodeInstance {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String instanceId;
    private String nodeId;
    private String nodeType;
    private Long tokenId;
    private Integer seq;
    private String status;
    private String outcome;
    private String waitKind;
    private JsonNode outputJson;
    private String reasonCode;
    private OffsetDateTime startedAt;
    private OffsetDateTime endedAt;
}
