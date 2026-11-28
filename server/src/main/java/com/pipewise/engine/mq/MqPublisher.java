package com.pipewise.engine.mq;

import com.pipewise.engine.entity.EventOutbox;

/** 领域事件出口：发件箱 → 消息总线（RocketMQ） */
public interface MqPublisher {

    boolean enabled();

    void publish(EventOutbox event) throws Exception;
}
