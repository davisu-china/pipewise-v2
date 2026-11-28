package com.pipewise.engine.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("wf_instance")
public class Instance {
    @TableId(type = IdType.INPUT)
    private String id;
    private Long definitionId;
    private String definitionKey;
    private Long versionId;
    private String businessKey;
    private String title;
    private String initiator;
    private String status;
    private String outcome;
    private Integer round;
    private Integer stepCount;
    private Integer incidentCount;
    private java.math.BigDecimal aiCost;
    private OffsetDateTime createdAt;
    private OffsetDateTime endedAt;
}
