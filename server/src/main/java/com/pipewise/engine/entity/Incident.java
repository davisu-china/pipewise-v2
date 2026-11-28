package com.pipewise.engine.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("wf_incident")
public class Incident {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String instanceId;
    private Long nodeInstanceId;
    private Long jobId;
    private String type;
    private JsonNode detail;
    private String status;
    private String resolution;
    private String resolvedBy;
    private OffsetDateTime resolvedAt;
    private OffsetDateTime createdAt;
}
