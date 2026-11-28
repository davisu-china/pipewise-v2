package com.pipewise.engine.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("wf_event_outbox")
public class EventOutbox {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String eventId;
    private String instanceId;
    private String eventType;
    private JsonNode payload;
    private String status;
    private Integer attempts;
    private OffsetDateTime nextRetryAt;
    private String lastError;
    private OffsetDateTime createdAt;
    private OffsetDateTime sentAt;
}
