package com.pipewise.engine.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

@Data
@TableName("ai_eval_result")
public class EvalResult {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long runId;
    private Long caseId;
    private String status;
    private JsonNode outputJson;
    private JsonNode scores;
    private Boolean passed;
    private Integer latencyMs;
    private String error;
}
