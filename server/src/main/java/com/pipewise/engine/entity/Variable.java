package com.pipewise.engine.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("wf_variable")
public class Variable {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String instanceId;
    private String name;
    private JsonNode valueJson;
    private OffsetDateTime updatedAt;
}
