package com.pipewise.engine.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("wf_form_data")
public class FormData {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String instanceId;
    private Long nodeInstanceId;
    private JsonNode data;
    private String submittedBy;
    private OffsetDateTime createdAt;
}
