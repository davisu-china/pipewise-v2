package com.pipewise.engine.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("ai_eval_case")
public class EvalCase {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long datasetId;
    private JsonNode inputJson;
    private JsonNode expectedJson;
    private String source;
    private OffsetDateTime createdAt;
}
