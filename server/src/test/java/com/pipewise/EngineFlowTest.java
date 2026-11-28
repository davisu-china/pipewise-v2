package com.pipewise;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.pipewise.ai.ActivityWorker;
import com.pipewise.ai.AgentService;
import com.pipewise.common.Json;
import com.pipewise.engine.*;
import com.pipewise.engine.entity.*;
import com.pipewise.engine.mapper.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class EngineFlowTest {

    @Autowired DefinitionService definitions;
    @Autowired InstanceService instances;
    @Autowired TaskService tasks;
    @Autowired AgentService agents;
    @Autowired JobWorker jobWorker;
    @Autowired ActivityWorker activityWorker;
    @Autowired JobMapper jobMapper;
    @Autowired TaskMapper taskMapper;
    @Autowired VariableMapper variableMapper;
    @Autowired JdbcTemplate jdbc;
    @Autowired InstanceMapper instanceMapper;

    @BeforeEach
    void reset() {
        jdbc.execute("""
                TRUNCATE wf_definition, wf_definition_version, wf_instance, wf_token, wf_join_scope,
                         wf_node_instance, wf_job, wf_variable, wf_variable_log, wf_sign_session,
                         wf_task, wf_incident, wf_audit_log, wf_form_data, ai_agent, ai_agent_version,
                         ai_agent_run RESTART IDENTITY CASCADE
                """);
    }

    // ------------------------------------------------------------------ 用例

    @Test
    void approvalFlowCompletesAfterApprove() {
        publish("leave", """
                {"schemaVersion":"2","key":"leave","name":"请假",
                 "variables":[{"name":"days","type":"number"}],
                 "nodes":[
                   {"id":"start","type":"start"},
                   {"id":"mgr","type":"approval","name":"主管审批","config":{"assignees":["initiator"]}},
                   {"id":"end","type":"end"}
                 ],
                 "edges":[
                   {"id":"e1","from":"start","to":"mgr"},
                   {"id":"e2","from":"mgr","to":"end","on":"approve"}
                 ]}
                """);

        Instance instance = instances.start("leave", null, "BK-1", "张三请假", "zhangsan",
                Json.parse("""
                        {"days": 2}
                        """));
        drain();

        assertThat(instances.detail(instance.getId()).get("instance")).isNotNull();
        Task task = openTask(instance.getId());
        assertThat(task.getStatus()).isEqualTo("CREATED");

        tasks.complete(task.getId(), task.getVersion(), "approve", "同意", null, "zhangsan");
        drain();

        Instance done = instanceMapper.selectById(instance.getId());
        assertThat(done.getStatus()).isEqualTo("COMPLETED");
        assertThat(done.getOutcome()).isEqualTo("done");
    }

    @Test
    void rejectWithoutTargetEdgeTerminatesInstance() {
        publish("purchase", """
                {"schemaVersion":"2","key":"purchase","name":"采购",
                 "variables":[{"name":"amount"}],
                 "nodes":[
                   {"id":"start","type":"start"},
                   {"id":"mgr","type":"approval","config":{"assignees":["initiator"]}},
                   {"id":"end","type":"end"}
                 ],
                 "edges":[
                   {"id":"e1","from":"start","to":"mgr"},
                   {"id":"e2","from":"mgr","to":"end","on":"approve"}
                 ]}
                """);
        Instance instance = instances.start("purchase", null, "BK-2", "采购服务器", "lisi",
                Json.parse("""
                        {"amount": 1000}
                        """));
        drain();

        Task task = openTask(instance.getId());
        tasks.complete(task.getId(), task.getVersion(), "reject", "预算不足", null, "lisi");

        Instance done = instanceMapper.selectById(instance.getId());
        assertThat(done.getStatus()).isEqualTo("TERMINATED");
        assertThat(done.getOutcome()).isEqualTo("rejected");
    }

    @Test
    void aiHighRiskRoutesToLegalApproval() {
        seedAgent();
        publish("contract", contractFlow());

        Instance instance = instances.start("contract", null, "C-1", "合同预审", "wangwu",
                Json.parse("""
                        {"amount": 600000}
                        """));
        drain();

        List<Task> open = openTasks(instance.getId());
        assertThat(open).hasSize(1);
        assertThat(open.get(0).getAssignee()).isEqualTo("role:legal");

        JsonNode vars = variables(instance.getId());
        assertThat(vars.get("risk").asText()).isEqualTo("high");

        tasks.complete(open.get(0).getId(), open.get(0).getVersion(), "approve", "确认", null, "wangwu");
        drain();
        assertThat(instanceMapper.selectById(instance.getId()).getStatus()).isEqualTo("COMPLETED");
    }

    @Test
    void lowConfidenceCreatesReviewTaskAndProceedsAfterAccept() {
        seedAgent();
        publish("contract2", contractFlow());
        Instance instance = instances.start("contract2", null, "C-2", "合同预审", "wangwu",
                Json.parse("""
                        {"amount": 100, "mockConfidence": 0.4}
                        """));
        drain();

        List<Task> open = openTasks(instance.getId());
        assertThat(open).hasSize(1);
        assertThat(open.get(0).getTaskKind()).isEqualTo("AI_REVIEW");

        tasks.review(open.get(0).getId(), "accept", null, "可接受", "wangwu");
        drain();

        assertThat(instanceMapper.selectById(instance.getId()).getStatus()).isEqualTo("COMPLETED");
    }

    @Test
    void hiddenFormFieldIsDroppedOnSubmit() {
        publish("expense", """
                {"schemaVersion":"2","key":"expense","name":"报销",
                 "variables":[{"name":"amount"},{"name":"bankAccount"}],
                 "nodes":[
                   {"id":"start","type":"start"},
                   {"id":"fill","type":"form","name":"填写",
                    "config":{"assignees":["initiator"],
                              "form":{"fields":[
                                {"key":"amount","type":"money","label":"金额","required":true},
                                {"key":"bankAccount","type":"text","label":"银行账号"}
                              ],
                              "permissions":{"bankAccount":"HIDDEN"}}}},
                   {"id":"end","type":"end"}
                 ],
                 "edges":[
                   {"id":"e1","from":"start","to":"fill"},
                   {"id":"e2","from":"fill","to":"end"}
                 ]}
                """);
        Instance instance = instances.start("expense", null, "E-1", "报销", "zhaoliu", Json.obj());
        drain();

        Task task = openTask(instance.getId());
        tasks.complete(task.getId(), task.getVersion(), null, null,
                Json.parse("""
                        {"amount": 120, "bankAccount": "6222-0000"}
                        """), "zhaoliu");
        drain();

        JsonNode vars = variables(instance.getId());
        assertThat(vars.get("amount").asDouble()).isEqualTo(120.0);
        assertThat(vars.has("bankAccount")).isFalse();
        assertThat(instanceMapper.selectById(instance.getId()).getStatus()).isEqualTo("COMPLETED");
    }

    @Test
    void parallelBranchesJoinBeforeCompleting() {
        publish("parallel", """
                {"schemaVersion":"2","key":"parallel","name":"并行",
                 "variables":[{"name":"note"}],
                 "nodes":[
                   {"id":"start","type":"start"},
                   {"id":"fork","type":"parallel_gateway","config":{"direction":"fork","pairedJoin":"join"}},
                   {"id":"a","type":"approval","config":{"assignees":["initiator"]}},
                   {"id":"b","type":"approval","config":{"assignees":["initiator"]}},
                   {"id":"join","type":"parallel_gateway","config":{"direction":"join"}},
                   {"id":"end","type":"end"}
                 ],
                 "edges":[
                   {"id":"e1","from":"start","to":"fork"},
                   {"id":"e2","from":"fork","to":"a"},
                   {"id":"e3","from":"fork","to":"b"},
                   {"id":"e4","from":"a","to":"join","on":"approve"},
                   {"id":"e5","from":"b","to":"join","on":"approve"},
                   {"id":"e6","from":"join","to":"end"}
                 ]}
                """);
        Instance instance = instances.start("parallel", null, "P-1", "并行", "tester", Json.obj());
        drain();

        List<Task> open = openTasks(instance.getId());
        assertThat(open).hasSize(2);

        tasks.complete(open.get(0).getId(), open.get(0).getVersion(), "approve", null, null, "tester");
        drain();
        assertThat(instanceMapper.selectById(instance.getId()).getStatus()).isEqualTo("RUNNING");

        tasks.complete(open.get(1).getId(), open.get(1).getVersion(), "approve", null, null, "tester");
        drain();
        assertThat(instanceMapper.selectById(instance.getId()).getStatus()).isEqualTo("COMPLETED");

        var incidents = jdbc.queryForList("SELECT type FROM wf_incident WHERE instance_id = ?", String.class,
                instance.getId());
        assertThat(incidents).isEmpty();
    }

    // ------------------------------------------------------------------ 辅助

    private String contractFlow() {
        return """
                {"schemaVersion":"2","key":"contract","name":"合同预审",
                 "variables":[{"name":"amount","type":"number"},{"name":"risk"},{"name":"mockConfidence"}],
                 "nodes":[
                   {"id":"start","type":"start"},
                   {"id":"ai","type":"ai_agent","name":"风险评估",
                    "config":{"agentKey":"risk","confidenceThreshold":0.7,
                              "inputMapping":{"amount":"ctx.amount","mockConfidence":"ctx.mockConfidence"},
                              "outputMapping":{"risk":"output.riskLevel"}}},
                   {"id":"gw","type":"exclusive_gateway"},
                   {"id":"legal","type":"approval","name":"法务审批","config":{"assignees":["role:legal"]}},
                   {"id":"end","type":"end"}
                 ],
                 "edges":[
                   {"id":"e1","from":"start","to":"ai"},
                   {"id":"e2","from":"ai","to":"gw","on":"ok"},
                   {"id":"e3","from":"gw","to":"legal","order":1,"condition":"ctx.risk == 'high'"},
                   {"id":"e4","from":"gw","to":"end","isDefault":true},
                   {"id":"e5","from":"legal","to":"end","on":"approve"}
                 ]}
                """;
    }

    private void seedAgent() {
        agents.create("risk", "合同风险评估", "assess", "测试用",
                Json.parse("""
                        {"systemPrompt":"评估合同风险","userTemplate":"金额 {{amount}}",
                         "modelPolicy":{"primary":"mock-large","temperature":0,"maxOutputTokens":500},
                         "confidence":{"suggestedThreshold":0.7},"gate":{"enabled":false}}
                        """));
        agents.publish("risk", "test", false, null);
    }

    private void publish(String key, String snapshot) {
        definitions.saveDraft(key, key, null, Json.parse(snapshot), 0);
        definitions.publish(key, "test");
    }

    private void drain() {
        for (int i = 0; i < 100; i++) {
            List<Job> jobs = jobMapper.selectList(new QueryWrapper<Job>()
                    .eq("status", "PENDING").orderByAsc("id").last("LIMIT 10"));
            if (jobs.isEmpty()) return;
            for (Job job : jobs) {
                if (EngineSupport.LANE_ACTIVITY.equals(job.getLane())) {
                    activityWorker.runJob(job);
                } else {
                    jobWorker.runJob(job);
                }
            }
        }
        throw new IllegalStateException("作业未收敛");
    }

    private Task openTask(String instanceId) {
        List<Task> open = openTasks(instanceId);
        assertThat(open).isNotEmpty();
        return open.get(0);
    }

    private List<Task> openTasks(String instanceId) {
        return taskMapper.selectList(new QueryWrapper<Task>()
                .eq("instance_id", instanceId).eq("status", "CREATED").orderByAsc("id"));
    }

    private JsonNode variables(String instanceId) {
        var map = Json.obj();
        for (Variable v : variableMapper.selectList(new QueryWrapper<Variable>().eq("instance_id", instanceId))) {
            map.set(v.getName(), v.getValueJson());
        }
        return map;
    }

}
