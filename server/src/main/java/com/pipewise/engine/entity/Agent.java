package com.pipewise.engine.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("ai_agent")
public class Agent {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String key;
    private String name;
    private String type;
    private String description;
    private JsonNode draftSpec;
    private Integer draftRev;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
}
