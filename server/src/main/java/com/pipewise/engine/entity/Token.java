package com.pipewise.engine.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("wf_token")
public class Token {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String instanceId;
    private String nodeId;
    private String status;
    private Long parentTokenId;
    private Long scopeId;
    private String branchKey;
    private Integer round;
    private OffsetDateTime createdAt;
    private OffsetDateTime consumedAt;
}
