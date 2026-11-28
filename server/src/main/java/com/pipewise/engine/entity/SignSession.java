package com.pipewise.engine.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("wf_sign_session")
public class SignSession {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String instanceId;
    private Long nodeInstanceId;
    private String nodeId;
    private String mode;
    private String style;
    private Integer expected;
    private Integer approved;
    private Integer rejected;
    private String status;
    private OffsetDateTime createdAt;
    private OffsetDateTime endedAt;
}
