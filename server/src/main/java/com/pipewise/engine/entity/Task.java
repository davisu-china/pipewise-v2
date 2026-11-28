package com.pipewise.engine.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("wf_task")
public class Task {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String instanceId;
    private Long nodeInstanceId;
    private String nodeId;
    private Long signSessionId;
    private String taskKind;
    private String assignee;
    private String title;
    private String status;
    private String verdict;
    private String comment;
    private JsonNode formData;
    private JsonNode aiOutput;
    private String review;
    @Version
    private Integer version;
    private OffsetDateTime createdAt;
    private OffsetDateTime completedAt;
}
