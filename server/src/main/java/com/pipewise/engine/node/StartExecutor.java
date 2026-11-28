package com.pipewise.engine.node;

import com.pipewise.engine.StepContext;
import com.pipewise.engine.StepResult;
import org.springframework.stereotype.Component;

@Component
public class StartExecutor implements NodeExecutor {
    @Override
    public String type() { return "start"; }

    @Override
    public StepResult enter(StepContext ctx) {
        return StepResult.Completed.of("ok");
    }
}
