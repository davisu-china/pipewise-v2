package com.pipewise.engine.mq;

import com.pipewise.engine.entity.EventOutbox;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** 默认实现：没接消息总线时只记录日志，不阻塞发件箱 */
@Component
@ConditionalOnProperty(name = "pipewise.mq.enabled", havingValue = "false", matchIfMissing = true)
public class LogMqPublisher implements MqPublisher {

    private static final Logger log = LoggerFactory.getLogger(LogMqPublisher.class);

    @Override
    public boolean enabled() { return false; }

    @Override
    public void publish(EventOutbox event) {
        log.debug("MQ 未启用，跳过事件 {}", event.getEventType());
    }
}
