package com.pipewise.engine.node;

import com.pipewise.engine.StepContext;
import com.pipewise.engine.StepResult;
import org.springframework.stereotype.Component;

/** 分叉由引擎登记汇聚作用域后统一推进；汇聚在引擎入口处拦截（23.x / 27 章） */
@Component
public class ParallelGatewayExecutor implements NodeExecutor {
    @Override
    public String type() { return "parallel_gateway"; }

    @Override
    public StepResult enter(StepContext ctx) {
        return StepResult.Completed.of("ok");
    }
}
