package com.pipewise.engine.node;

import com.fasterxml.jackson.databind.JsonNode;
import com.pipewise.engine.*;
import com.pipewise.engine.entity.SignSession;
import com.pipewise.engine.entity.Task;
import com.pipewise.engine.mapper.SignSessionMapper;
import com.pipewise.engine.mapper.TaskMapper;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.List;

/** 审批节点：建签核会话 + 任务，等待人工裁决（8.4） */
@Component
public class ApprovalExecutor implements NodeExecutor {

    private final SignSessionMapper sessionMapper;
    private final TaskMapper taskMapper;
    private final AssigneeResolver resolver;

    public ApprovalExecutor(SignSessionMapper sessionMapper, TaskMapper taskMapper, AssigneeResolver resolver) {
        this.sessionMapper = sessionMapper;
        this.taskMapper = taskMapper;
        this.resolver = resolver;
    }

    @Override
    public String type() { return "approval"; }

    @Override
    public StepResult enter(StepContext ctx) {
        List<String> assignees = resolver.resolve(ctx.cfg("assignees"), ctx.instance);
        if (assignees.isEmpty()) assignees = List.of(ctx.instance.getInitiator());

        String mode = ctx.cfgText("signMode", "ANY").toUpperCase();
        String style = ctx.cfgText("signStyle", "PARALLEL").toUpperCase();
        if (!List.of("ANY", "ALL", "RACE").contains(mode)) mode = "ANY";
        if (!"SERIAL".equals(style)) style = "PARALLEL";

        SignSession session = new SignSession();
        session.setInstanceId(ctx.instance.getId());
        session.setNodeInstanceId(ctx.nodeInstance.getId());
        session.setNodeId(ctx.node.id());
        session.setMode(mode);
        session.setStyle(style);
        session.setExpected(assignees.size());
        session.setApproved(0);
        session.setRejected(0);
        session.setStatus("PENDING");
        session.setCreatedAt(OffsetDateTime.now());
        sessionMapper.insert(session);

        for (int i = 0; i < assignees.size(); i++) {
            String status = ("SERIAL".equals(style) && i > 0) ? "PENDING" : "CREATED";
            Task task = new Task();
            task.setInstanceId(ctx.instance.getId());
            task.setNodeInstanceId(ctx.nodeInstance.getId());
            task.setNodeId(ctx.node.id());
            task.setSignSessionId(session.getId());
            task.setTaskKind("HUMAN");
            task.setAssignee(assignees.get(i));
            task.setTitle(ctx.instance.getTitle() + " · " + ctx.node.displayName());
            task.setStatus(status);
            task.setVersion(0);
            task.setCreatedAt(OffsetDateTime.now());
            taskMapper.insert(task);
            ctx.support.audit(ctx.instance.getId(), "task.created", "system",
                    com.pipewise.common.Json.obj().put("taskId", task.getId()).put("assignee", assignees.get(i)));
        }
        return StepResult.Waiting.task();
    }
}
