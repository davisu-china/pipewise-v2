package com.pipewise.engine.node;

import com.pipewise.engine.*;
import com.pipewise.engine.entity.Task;
import com.pipewise.engine.mapper.TaskMapper;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.List;

/** 人工填写节点：只产生一个填写任务，无同意/否决语义 */
@Component
public class FormExecutor implements NodeExecutor {

    private final TaskMapper taskMapper;
    private final AssigneeResolver resolver;

    public FormExecutor(TaskMapper taskMapper, AssigneeResolver resolver) {
        this.taskMapper = taskMapper;
        this.resolver = resolver;
    }

    @Override
    public String type() { return "form"; }

    @Override
    public StepResult enter(StepContext ctx) {
        List<String> assignees = resolver.resolve(ctx.cfg("assignees"), ctx.instance);
        if (assignees.isEmpty()) assignees = List.of(ctx.instance.getInitiator());

        for (String assignee : assignees) {
            Task task = new Task();
            task.setInstanceId(ctx.instance.getId());
            task.setNodeInstanceId(ctx.nodeInstance.getId());
            task.setNodeId(ctx.node.id());
            task.setTaskKind("FORM");
            task.setAssignee(assignee);
            task.setTitle(ctx.instance.getTitle() + " · " + ctx.node.displayName());
            task.setStatus("CREATED");
            task.setVersion(0);
            task.setCreatedAt(OffsetDateTime.now());
            taskMapper.insert(task);
        }
        return StepResult.Waiting.task();
    }
}
