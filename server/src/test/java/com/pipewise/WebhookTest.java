package com.pipewise;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pipewise.common.ApiException;
import com.pipewise.common.Json;
import com.pipewise.engine.EngineSupport;
import com.pipewise.engine.OutboxWorker;
import com.pipewise.engine.WebhookService;
import com.pipewise.engine.entity.EventOutbox;
import com.pipewise.engine.entity.WebhookDelivery;
import com.pipewise.engine.mapper.EventOutboxMapper;
import com.pipewise.engine.mapper.WebhookDeliveryMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class WebhookTest {

    @Autowired WebhookService webhooks;
    @Autowired OutboxWorker outboxWorker;
    @Autowired EngineSupport support;
    @Autowired EventOutboxMapper outboxMapper;
    @Autowired WebhookDeliveryMapper deliveryMapper;
    @Autowired JdbcTemplate jdbc;

    private HttpServer server;
    private final Map<String, String> received = new ConcurrentHashMap<>();

    @BeforeEach
    void setUp() throws Exception {
        jdbc.execute("""
                TRUNCATE wf_event_outbox, webhook_subscription, webhook_delivery RESTART IDENTITY CASCADE
                """);
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/hook", exchange -> {
            received.put("event", exchange.getRequestHeaders().getFirst("X-PipeWise-Event"));
            received.put("signature", exchange.getRequestHeaders().getFirst("X-PipeWise-Signature"));
            received.put("timestamp", exchange.getRequestHeaders().getFirst("X-PipeWise-Timestamp"));
            received.put("body", new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void tearDown() {
        if (server != null) server.stop(0);
    }

    @Test
    void deliversSignedWebhookAndMarksEventDone() {
        int port = server.getAddress().getPort();
        webhooks.create("http://127.0.0.1:" + port + "/hook", "s3cret", List.of());

        support.emit("inst_webhook_test", "task.completed", Json.obj().put("taskId", 42));
        EventOutbox event = outboxMapper.selectOne(new QueryWrapper<EventOutbox>().last("LIMIT 1"));
        outboxWorker.dispatch(event);

        assertThat(received.get("event")).isEqualTo("task.completed");
        assertThat(received.get("body")).contains("\"taskId\":42");
        assertThat(received.get("signature")).isEqualTo(
                WebhookService.sign("s3cret", received.get("timestamp"), received.get("body")));

        EventOutbox after = outboxMapper.selectById(event.getId());
        assertThat(after.getStatus()).isEqualTo("DONE");

        List<WebhookDelivery> deliveries = deliveryMapper.selectList(null);
        assertThat(deliveries).hasSize(1);
        assertThat(deliveries.get(0).getStatus()).isEqualTo("SUCCEEDED");
    }

    @Test
    void failedDeliveryIsRetried() {
        webhooks.create("http://127.0.0.1:1/nowhere", "s3cret", List.of());
        support.emit("inst_webhook_test", "instance.completed", Json.obj());
        EventOutbox event = outboxMapper.selectOne(new QueryWrapper<EventOutbox>().last("LIMIT 1"));
        outboxWorker.dispatch(event);

        EventOutbox after = outboxMapper.selectById(event.getId());
        assertThat(after.getStatus()).isEqualTo("PENDING");
        assertThat(after.getAttempts()).isEqualTo(1);
        assertThat(after.getNextRetryAt()).isAfter(java.time.OffsetDateTime.now());
    }

    @Test
    void blocksPrivateAddressesByDefault() {
        ReflectionTestUtils.setField(webhooks, "allowPrivate", false);
        assertThatThrownBy(() -> webhooks.assertSafeUrl("http://127.0.0.1:8080/hook"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("内网");
        assertThatThrownBy(() -> webhooks.assertSafeUrl("file:///etc/passwd"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("http");
        ReflectionTestUtils.setField(webhooks, "allowPrivate", true);
    }
}
