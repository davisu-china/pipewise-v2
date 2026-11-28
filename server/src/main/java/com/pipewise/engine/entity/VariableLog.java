package com.pipewise.engine.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("wf_variable_log")
public class VariableLog {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String instanceId;
    private String name;
    private JsonNode oldValue;
    private JsonNode newValue;
    private String sourceNode;
    private String actor;
    private OffsetDateTime createdAt;
}
