package com.pipewise.engine.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("ai_agent_run")
public class AgentRun {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String source;
    private Long agentVersionId;
    private String instanceId;
    private Long nodeInstanceId;
    private String model;
    private String status;
    private JsonNode inputJson;
    private JsonNode outputJson;
    private java.math.BigDecimal confidence;
    private String errorCode;
    private String errorDetail;
    private Integer inputTokens;
    private Integer outputTokens;
    private java.math.BigDecimal cost;
    private Integer latencyMs;
    private OffsetDateTime createdAt;
}
