package com.pipewise.engine;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pipewise.common.Json;
import com.pipewise.engine.entity.EventOutbox;
import com.pipewise.engine.entity.WebhookDelivery;
import com.pipewise.engine.entity.WebhookSubscription;
import com.pipewise.engine.mapper.EventOutboxMapper;
import com.pipewise.engine.mapper.WebhookDeliveryMapper;
import com.pipewise.engine.mapper.WebhookSubscriptionMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;

/** 发件箱中继 → Webhook 投递（32.2）：至少一次、签名、退避、死信 */
@Component
public class OutboxWorker {

    private static final Logger log = LoggerFactory.getLogger(OutboxWorker.class);
    private static final int MAX_ATTEMPTS = 5;

    private final EventOutboxMapper outboxMapper;
    private final WebhookSubscriptionMapper subscriptionMapper;
    private final WebhookDeliveryMapper deliveryMapper;
    private final WebhookService webhooks;
    private final com.pipewise.engine.mq.MqPublisher mqPublisher;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @Value("${pipewise.webhook.enabled:true}")
    private boolean enabled;

    public OutboxWorker(EventOutboxMapper outboxMapper, WebhookSubscriptionMapper subscriptionMapper,
                        WebhookDeliveryMapper deliveryMapper, WebhookService webhooks,
                        com.pipewise.engine.mq.MqPublisher mqPublisher) {
        this.outboxMapper = outboxMapper;
        this.subscriptionMapper = subscriptionMapper;
        this.deliveryMapper = deliveryMapper;
        this.webhooks = webhooks;
        this.mqPublisher = mqPublisher;
    }

    @Scheduled(fixedDelayString = "${pipewise.webhook.poll-ms:2000}")
    public void tick() {
        if (!enabled) return;
        List<EventOutbox> events = outboxMapper.selectList(new QueryWrapper<EventOutbox>()
                .eq("status", "PENDING").le("next_retry_at", OffsetDateTime.now())
                .orderByAsc("id").last("LIMIT 20"));
        for (EventOutbox event : events) {
            dispatch(event);
        }
    }

    /** 单条事件投递（供 Worker 与测试共用） */
    public void dispatch(EventOutbox event) {
        List<WebhookSubscription> subs = subscriptionMapper.selectList(new QueryWrapper<WebhookSubscription>()
                .eq("active", true));
        boolean allOk = true;
        String lastError = null;

        for (WebhookSubscription sub : subs) {
            if (!matches(sub, event.getEventType())) continue;
            if (!deliver(sub, event)) {
                allOk = false;
                lastError = "delivery failed";
            }
        }

        if (mqPublisher.enabled()) {
            try {
                mqPublisher.publish(event);
            } catch (Exception e) {
                allOk = false;
                lastError = "MQ: " + e.getMessage();
            }
        }

        if (allOk) {
            event.setStatus("DONE");
            event.setSentAt(OffsetDateTime.now());
        } else {
            int attempts = event.getAttempts() + 1;
            event.setAttempts(attempts);
            event.setLastError(lastError);
            if (attempts >= MAX_ATTEMPTS) {
                event.setStatus("DEAD");
            } else {
                event.setNextRetryAt(OffsetDateTime.now().plusSeconds((long) Math.pow(2, attempts) * 5));
            }
        }
        outboxMapper.updateById(event);
    }

    private boolean matches(WebhookSubscription sub, String type) {
        var types = sub.getEventTypes();
        if (types == null || !types.isArray() || types.isEmpty()) return true;
        for (var t : types) {
            if (t.asText().equals(type) || "*".equals(t.asText())) return true;
        }
        return false;
    }

    private boolean deliver(WebhookSubscription sub, EventOutbox event) {
        String body = Json.write(event.getPayload());
        String timestamp = String.valueOf(System.currentTimeMillis() / 1000);
        String signature = WebhookService.sign(sub.getSecret(), timestamp, body);

        WebhookDelivery delivery = deliveryMapper.selectOne(new QueryWrapper<WebhookDelivery>()
                .eq("subscription_id", sub.getId()).eq("event_id", event.getEventId()));
        if (delivery == null) {
            delivery = new WebhookDelivery();
            delivery.setSubscriptionId(sub.getId());
            delivery.setEventId(event.getEventId());
            delivery.setUrl(sub.getUrl());
            delivery.setStatus("PENDING");
            delivery.setAttempts(0);
            delivery.setCreatedAt(OffsetDateTime.now());
            deliveryMapper.insert(delivery);
        } else if ("SUCCEEDED".equals(delivery.getStatus())) {
            return true;
        }

        try {
            webhooks.assertSafeUrl(sub.getUrl());
            HttpRequest request = HttpRequest.newBuilder(URI.create(sub.getUrl()))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json")
                    .header("X-PipeWise-Event", event.getEventType())
                    .header("X-PipeWise-Event-Id", event.getEventId())
                    .header("X-PipeWise-Timestamp", timestamp)
                    .header("X-PipeWise-Signature", signature)
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            delivery.setAttempts(delivery.getAttempts() + 1);
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                delivery.setStatus("SUCCEEDED");
                delivery.setDeliveredAt(OffsetDateTime.now());
                deliveryMapper.updateById(delivery);
                return true;
            }
            delivery.setStatus("FAILED");
            delivery.setLastError("HTTP " + response.statusCode());
            deliveryMapper.updateById(delivery);
            return false;
        } catch (Exception e) {
            delivery.setAttempts(delivery.getAttempts() + 1);
            delivery.setStatus("FAILED");
            delivery.setLastError(e.getMessage());
            deliveryMapper.updateById(delivery);
            log.warn("webhook delivery failed: {}", e.getMessage());
            return false;
        }
    }
}
