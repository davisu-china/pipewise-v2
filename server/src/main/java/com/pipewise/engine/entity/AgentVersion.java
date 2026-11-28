package com.pipewise.engine.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("ai_agent_version")
public class AgentVersion {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long agentId;
    private Integer version;
    private JsonNode spec;
    private String contentHash;
    private String status;
    private String gateStatus;
    private String waiveReason;
    private String createdBy;
    private OffsetDateTime createdAt;
}
