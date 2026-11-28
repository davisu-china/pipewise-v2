package com.pipewise.engine.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("webhook_delivery")
public class WebhookDelivery {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long subscriptionId;
    private String eventId;
    private String url;
    private String status;
    private Integer attempts;
    private String lastError;
    private OffsetDateTime createdAt;
    private OffsetDateTime deliveredAt;
}
