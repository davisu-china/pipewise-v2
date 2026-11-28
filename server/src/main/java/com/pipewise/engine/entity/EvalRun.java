package com.pipewise.engine.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("ai_eval_run")
public class EvalRun {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String agentKey;
    private Long agentVersionId;
    private JsonNode spec;
    private String specHash;
    private Long datasetId;
    private String status;
    private Integer total;
    private Integer done;
    private JsonNode metrics;
    private JsonNode gateResult;
    private String createdBy;
    private OffsetDateTime createdAt;
    private OffsetDateTime endedAt;
}
