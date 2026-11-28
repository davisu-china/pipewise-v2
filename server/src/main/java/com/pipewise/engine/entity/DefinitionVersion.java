package com.pipewise.engine.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("wf_definition_version")
public class DefinitionVersion {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long definitionId;
    private Integer version;
    private JsonNode snapshot;
    private String contentHash;
    private String publishedBy;
    private OffsetDateTime createdAt;
}
