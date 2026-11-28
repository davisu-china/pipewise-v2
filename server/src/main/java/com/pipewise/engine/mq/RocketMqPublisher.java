package com.pipewise.engine.mq;

import com.pipewise.common.Json;
import com.pipewise.engine.entity.EventOutbox;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.common.message.Message;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * RocketMQ 生产者：发件箱中继是唯一生产者（32 章）。
 * 启用方式：pipewise.mq.enabled=true + namesrv 地址。
 */
@Component
@ConditionalOnProperty(name = "pipewise.mq.enabled", havingValue = "true")
public class RocketMqPublisher implements MqPublisher {

    private static final Logger log = LoggerFactory.getLogger(RocketMqPublisher.class);

    @Value("${pipewise.mq.namesrv:127.0.0.1:9876}")
    private String namesrv;

    @Value("${pipewise.mq.topic:pipewise_event}")
    private String topic;

    @Value("${pipewise.mq.producer-group:pw-outbox-relay}")
    private String group;

    private DefaultMQProducer producer;

    @PostConstruct
    void start() {
        try {
            producer = new DefaultMQProducer(group);
            producer.setNamesrvAddr(namesrv);
            producer.setSendMsgTimeout(5000);
            producer.start();
            log.info("RocketMQ producer started: namesrv={}, topic={}", namesrv, topic);
        } catch (Exception e) {
            log.error("RocketMQ producer 启动失败，事件会积压在发件箱: {}", e.getMessage());
            producer = null;
        }
    }

    @Override
    public boolean enabled() { return producer != null; }

    @Override
    public void publish(EventOutbox event) throws Exception {
        if (producer == null) throw new IllegalStateException("RocketMQ producer 未就绪");
        Message message = new Message(topic, event.getEventType(),
                event.getEventId(), Json.write(event.getPayload()).getBytes(StandardCharsets.UTF_8));
        message.putUserProperty("instanceId", String.valueOf(event.getInstanceId()));
        producer.send(message);
    }

    @PreDestroy
    void stop() {
        if (producer != null) producer.shutdown();
    }
}
