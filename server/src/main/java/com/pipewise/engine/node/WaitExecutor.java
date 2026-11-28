package com.pipewise.engine.node;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pipewise.common.Json;
import com.pipewise.engine.EngineSupport;
import com.pipewise.engine.StepContext;
import com.pipewise.engine.StepResult;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;

/** 等待节点：把 TIMER_FIRE 作业推到未来某个时间，作业队列到点才会被领取 */
@Component
public class WaitExecutor implements NodeExecutor {

    @Override
    public String type() { return "wait"; }

    @Override
    public StepResult enter(StepContext ctx) {
        int seconds = Math.max(1, ctx.cfgInt("seconds", 60));
        ObjectNode payload = Json.obj();
        payload.put("nodeInstanceId", ctx.nodeInstance.getId());
        ctx.support.enqueueAt(EngineSupport.LANE_ENGINE, "TIMER_FIRE", ctx.instance.getId(),
                ctx.nodeInstance.getId(), payload, OffsetDateTime.now().plusSeconds(seconds));
        return StepResult.Waiting.timer();
    }
}
