package com.pipewise;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pipewise.ai.ActivityWorker;
import com.pipewise.common.Json;
import com.pipewise.engine.*;
import com.pipewise.engine.entity.Instance;
import com.pipewise.engine.entity.Job;
import com.pipewise.engine.mapper.JobMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.net.InetSocketAddress;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class ServiceWaitTest {

    @Autowired DefinitionService definitions;
    @Autowired InstanceService instances;
    @Autowired EngineService engine;
    @Autowired JobWorker jobWorker;
    @Autowired ActivityWorker activityWorker;
    @Autowired JobMapper jobMapper;
    @Autowired com.pipewise.engine.mapper.InstanceMapper instanceMapper;
    @Autowired JdbcTemplate jdbc;

    private HttpServer server;

    @BeforeEach
    void setUp() throws Exception {
        jdbc.execute("""
                TRUNCATE wf_definition, wf_definition_version, wf_instance, wf_token, wf_join_scope,
                         wf_node_instance, wf_job, wf_variable, wf_variable_log, wf_sign_session,
                         wf_task, wf_incident, wf_audit_log, wf_form_data, wf_event_outbox
                         RESTART IDENTITY CASCADE
                """);
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/price", exchange -> {
            byte[] body = "{\"price\": 128}".getBytes();
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void tearDown() {
        if (server != null) server.stop(0);
    }

    @Test
    void serviceNodeCallsHttpAndWaitNodeFires() throws Exception {
        int port = server.getAddress().getPort();
        String flow = """
                {"schemaVersion":"2","key":"svc","name":"服务与等待",
                 "variables":[{"name":"price"}],
                 "nodes":[
                   {"id":"start","type":"start"},
                   {"id":"call","type":"service","name":"查价",
                    "config":{"url":"http://127.0.0.1:%d/api/price","method":"GET",
                              "outputMapping":{"price":"output.body.price"}}},
                   {"id":"wait","type":"wait","name":"等 1 秒","config":{"seconds":1}},
                   {"id":"end","type":"end"}
                 ],
                 "edges":[
                   {"id":"e1","from":"start","to":"call"},
                   {"id":"e2","from":"call","to":"wait","on":"ok"},
                   {"id":"e3","from":"wait","to":"end"}
                 ]}
                """.formatted(port);
        definitions.saveDraft("svc", "服务与等待", null, Json.parse(flow), 0);
        definitions.publish("svc", "test");

        Instance instance = instances.start("svc", null, "S-1", "服务节点", "tester", Json.obj());

        drain();
        Instance afterService = instanceMapper.selectById(instance.getId());
        assertThat(afterService.getStatus()).isEqualTo("RUNNING");
        assertThat(engine.support().loadVariables(instance.getId()).get("price").asInt()).isEqualTo(128);

        Thread.sleep(1400);
        drain();
        assertThat(instanceMapper.selectById(instance.getId()).getStatus()).isEqualTo("COMPLETED");
    }

    private void drain() {
        for (int i = 0; i < 50; i++) {
            List<Job> jobs = jobMapper.selectList(new QueryWrapper<Job>()
                    .eq("status", "PENDING")
                    .le("available_at", java.time.OffsetDateTime.now())
                    .orderByAsc("id").last("LIMIT 10"));
            if (jobs.isEmpty()) return;
            for (Job job : jobs) {
                if (EngineSupport.LANE_ACTIVITY.equals(job.getLane())) activityWorker.runJob(job);
                else jobWorker.runJob(job);
            }
        }
    }
}
