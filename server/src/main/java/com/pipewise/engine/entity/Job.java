package com.pipewise.engine.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("wf_job")
public class Job {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String lane;
    private String jobType;
    private String instanceId;
    private Long refId;
    private JsonNode payload;
    private String status;
    private Integer priority;
    private OffsetDateTime availableAt;
    private OffsetDateTime leaseUntil;
    private String workerId;
    private Integer attempts;
    private Integer maxAttempts;
    private String lastError;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
}
