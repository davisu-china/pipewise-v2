package com.pipewise.engine.node;

import com.pipewise.engine.StepContext;
import com.pipewise.engine.StepResult;
import org.springframework.stereotype.Component;

/** 条件求值在出边选择阶段完成，这里只负责通过（见 EdgeSelector） */
@Component
public class ExclusiveGatewayExecutor implements NodeExecutor {
    @Override
    public String type() { return "exclusive_gateway"; }

    @Override
    public StepResult enter(StepContext ctx) {
        return StepResult.Completed.of("ok");
    }
}
