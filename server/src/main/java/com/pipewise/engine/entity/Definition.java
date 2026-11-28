package com.pipewise.engine.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("wf_definition")
public class Definition {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String key;
    private String name;
    private String description;
    private JsonNode draftSchema;
    private Integer draftRev;
    private Integer defaultVersion;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
}
