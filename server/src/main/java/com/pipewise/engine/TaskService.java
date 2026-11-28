package com.pipewise.engine;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pipewise.common.ApiException;
import com.pipewise.common.Json;
import com.pipewise.engine.entity.*;
import com.pipewise.engine.mapper.*;
import com.pipewise.form.FormEngine;
import com.pipewise.model.FlowDefinition;
import com.pipewise.model.FlowDefinition.NodeDef;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 任务中心：提交、签核裁决、AI 复核（8 章 / 10.5） */
@Service
public class TaskService {

    private final TaskMapper taskMapper;
    private final SignSessionMapper sessionMapper;
    private final InstanceMapper instanceMapper;
    private final EngineSupport support;
    private final EngineService engine;
    private final FormEngine formEngine;

    public TaskService(TaskMapper taskMapper, SignSessionMapper sessionMapper,
                       InstanceMapper instanceMapper, EngineSupport support,
                       EngineService engine, FormEngine formEngine) {
        this.taskMapper = taskMapper;
        this.sessionMapper = sessionMapper;
        this.instanceMapper = instanceMapper;
        this.support = support;
        this.engine = engine;
        this.formEngine = formEngine;
    }

    public List<Task> list(String assignee, String status) {
        var query = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Task>();
        if (assignee != null && !assignee.isBlank()) query.eq("assignee", assignee);
        if (status != null && !status.isBlank()) query.eq("status", status);
        query.orderByDesc("created_at").last("LIMIT 200");
        return taskMapper.selectList(query);
    }

    public Map<String, Object> detail(Long taskId) {
        Task task = taskMapper.selectById(taskId);
        if (task == null) throw ApiException.notFound("任务");
        Instance instance = instanceMapper.selectById(task.getInstanceId());
        FlowDefinition flow = support.snapshot(instance.getVersionId());
        NodeDef node = flow.node(task.getNodeId());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("task", task);
        result.put("instance", instance);
        result.put("node", node);
        result.put("variables", support.loadVariables(instance.getId()));
        if (node != null && node.config() != null) {
            JsonNode form = node.config().get("form");
            result.put("form", formEngine.resolve(form, support.loadVariables(instance.getId())));
            JsonNode aiPanel = node.config().get("aiPanel");
            if (aiPanel != null) result.put("aiPanel", aiPanel);
        }
        if (task.getAiOutput() != null) result.put("aiOutput", task.getAiOutput());
        return result;
    }

    @Transactional
    public Task complete(Long taskId, int version, String verdict, String comment, JsonNode formData, String actor) {
        Task task = taskMapper.selectForUpdate(taskId);
        if (task == null) throw ApiException.notFound("任务");
        if (!"CREATED".equals(task.getStatus())) {
            throw ApiException.conflict("TASK_ALREADY_HANDLED", "任务已处理");
        }
        if (task.getVersion() != version) {
            throw ApiException.conflict("TASK_VERSION_CONFLICT", "任务已被他人更新，请刷新");
        }

        Instance instance = instanceMapper.selectForUpdate(task.getInstanceId());
        FlowDefinition flow = support.snapshot(instance.getVersionId());
        NodeDef node = flow.node(task.getNodeId());

        JsonNode form = node != null && node.config() != null ? node.config().get("form") : null;
        ObjectNode data = formEngine.validate(form, formData, support.loadVariables(instance.getId()));
        Map<String, JsonNode> patch = new LinkedHashMap<>();
        data.fields().forEachRemaining(e -> patch.put(e.getKey(), e.getValue()));

        if ("FORM".equals(task.getTaskKind())) {
            taskMapper.completeCas(taskId, version, "submit", comment, data, null);
            support.audit(task.getInstanceId(), "task.completed", actor,
                    Json.obj().put("taskId", taskId).put("verdict", "submit"));
            engine.resumeNode(task.getNodeInstanceId(), "ok", patch, data, actor);
            return taskMapper.selectById(taskId);
        }

        if (!"approve".equals(verdict) && !"reject".equals(verdict)) {
            throw ApiException.badRequest("verdict 必须是 approve 或 reject");
        }
        taskMapper.completeCas(taskId, version, verdict, comment, data, null);
        support.audit(task.getInstanceId(), "task.completed", actor,
                Json.obj().put("taskId", taskId).put("verdict", verdict));
        support.emit(task.getInstanceId(), "task.completed",
                Json.obj().put("taskId", taskId).put("verdict", verdict).put("assignee", task.getAssignee()));

        SignSession session = sessionMapper.selectForUpdate(task.getSignSessionId());
        if (session == null) {
            engine.resumeNode(task.getNodeInstanceId(), verdict, patch, data, actor);
            return taskMapper.selectById(taskId);
        }

        int approved = session.getApproved() + ("approve".equals(verdict) ? 1 : 0);
        int rejected = session.getRejected() + ("reject".equals(verdict) ? 1 : 0);
        session.setApproved(approved);
        session.setRejected(rejected);

        SignDecision.Status decision = SignDecision.decide(session.getMode(), session.getExpected(), approved, rejected);
        if (decision == SignDecision.Status.PENDING) {
            sessionMapper.updateById(session);
            if ("SERIAL".equals(session.getStyle())) activateNext(session.getId());
            return taskMapper.selectById(taskId);
        }

        session.setStatus(decision.name());
        session.setEndedAt(OffsetDateTime.now());
        sessionMapper.updateById(session);
        cancelOpen(session.getId());

        String outcome = decision == SignDecision.Status.APPROVED ? "approve" : "reject";
        engine.resumeNode(task.getNodeInstanceId(), outcome, patch, data, actor);
        return taskMapper.selectById(taskId);
    }

    @Transactional
    public Task review(Long taskId, String action, JsonNode output, String comment, String actor) {
        Task task = taskMapper.selectForUpdate(taskId);
        if (task == null) throw ApiException.notFound("任务");
        if (!"AI_REVIEW".equals(task.getTaskKind())) throw ApiException.badRequest("不是 AI 复核任务");
        if (!"CREATED".equals(task.getStatus())) throw ApiException.conflict("TASK_ALREADY_HANDLED", "任务已处理");

        JsonNode effective = switch (action == null ? "" : action) {
            case "accept" -> task.getAiOutput();
            case "edit", "override" -> {
                if (output == null) throw ApiException.badRequest("缺少 output");
                yield output;
            }
            default -> throw ApiException.badRequest("action 必须是 accept / edit / override");
        };

        taskMapper.completeCas(taskId, task.getVersion(), "submit", comment, null, action);
        support.audit(task.getInstanceId(), "ai.review." + action, actor,
                Json.obj().put("taskId", taskId));

        engine.resumeNode(task.getNodeInstanceId(), "ok", null, effective, actor);
        return taskMapper.selectById(taskId);
    }

    @Transactional
    public Task transfer(Long taskId, String to, String actor, String comment) {
        Task task = taskMapper.selectForUpdate(taskId);
        if (task == null) throw ApiException.notFound("任务");
        if (!"CREATED".equals(task.getStatus())) throw ApiException.conflict("TASK_ALREADY_HANDLED", "任务已处理");
        if (to == null || to.isBlank()) throw ApiException.badRequest("缺少转交对象");

        Task update = new Task();
        update.setId(task.getId());
        update.setStatus("TRANSFERRED");
        update.setComment(comment);
        update.setVersion(task.getVersion() + 1);
        taskMapper.updateById(update);

        Task next = new Task();
        next.setInstanceId(task.getInstanceId());
        next.setNodeInstanceId(task.getNodeInstanceId());
        next.setNodeId(task.getNodeId());
        next.setSignSessionId(task.getSignSessionId());
        next.setTaskKind(task.getTaskKind());
        next.setAssignee(to);
        next.setTitle(task.getTitle());
        next.setStatus("CREATED");
        next.setVersion(0);
        next.setCreatedAt(java.time.OffsetDateTime.now());
        taskMapper.insert(next);

        support.audit(task.getInstanceId(), "task.transferred", actor,
                Json.obj().put("from", task.getAssignee()).put("to", to));
        return next;
    }

    @Transactional
    public Task addSign(Long taskId, String assignee, String actor) {
        Task task = taskMapper.selectForUpdate(taskId);
        if (task == null) throw ApiException.notFound("任务");
        if (!"CREATED".equals(task.getStatus())) throw ApiException.conflict("TASK_ALREADY_HANDLED", "任务已处理");
        if (assignee == null || assignee.isBlank()) throw ApiException.badRequest("缺少加签对象");

        Task next = new Task();
        next.setInstanceId(task.getInstanceId());
        next.setNodeInstanceId(task.getNodeInstanceId());
        next.setNodeId(task.getNodeId());
        next.setSignSessionId(task.getSignSessionId());
        next.setTaskKind(task.getTaskKind());
        next.setAssignee(assignee);
        next.setTitle(task.getTitle());
        next.setStatus("CREATED");
        next.setVersion(0);
        next.setCreatedAt(java.time.OffsetDateTime.now());
        taskMapper.insert(next);

        if (task.getSignSessionId() != null) {
            SignSession session = sessionMapper.selectForUpdate(task.getSignSessionId());
            if (session != null) {
                session.setExpected(session.getExpected() + 1);
                sessionMapper.updateById(session);
            }
        }
        support.audit(task.getInstanceId(), "task.added_sign", actor,
                Json.obj().put("assignee", assignee));
        return next;
    }

    @Transactional
    public void returnToStart(Long taskId, String actor, String reason) {
        Task task = taskMapper.selectForUpdate(taskId);
        if (task == null) throw ApiException.notFound("任务");
        if (!"CREATED".equals(task.getStatus())) throw ApiException.conflict("TASK_ALREADY_HANDLED", "任务已处理");
        engine.returnToStart(task.getInstanceId(), actor, reason);
    }

    private void cancelOpen(Long sessionId) {
        var query = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Task>()
                .eq("sign_session_id", sessionId).eq("status", "CREATED");
        for (Task t : taskMapper.selectList(query)) {
            Task update = new Task();
            update.setId(t.getId());
            update.setStatus("CANCELED");
            taskMapper.updateById(update);
        }
        var pending = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Task>()
                .eq("sign_session_id", sessionId).eq("status", "PENDING");
        for (Task t : taskMapper.selectList(pending)) {
            Task update = new Task();
            update.setId(t.getId());
            update.setStatus("CANCELED");
            taskMapper.updateById(update);
        }
    }

    private void activateNext(Long sessionId) {
        var query = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Task>()
                .eq("sign_session_id", sessionId).eq("status", "PENDING")
                .orderByAsc("id").last("LIMIT 1");
        Task next = taskMapper.selectOne(query);
        if (next != null) {
            Task update = new Task();
            update.setId(next.getId());
            update.setStatus("CREATED");
            taskMapper.updateById(update);
        }
    }
}
