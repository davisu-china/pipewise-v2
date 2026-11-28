package com.pipewise.engine.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("webhook_subscription")
public class WebhookSubscription {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String url;
    private String secret;
    private JsonNode eventTypes;
    private Boolean active;
    private OffsetDateTime createdAt;
}
