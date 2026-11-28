package com.pipewise.engine.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("wf_audit_log")
public class AuditLog {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String instanceId;
    private String action;
    private String actor;
    private JsonNode detail;
    private OffsetDateTime createdAt;
}
