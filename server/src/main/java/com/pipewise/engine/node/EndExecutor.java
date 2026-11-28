package com.pipewise.engine.node;

import com.pipewise.engine.StepContext;
import com.pipewise.engine.StepResult;
import org.springframework.stereotype.Component;

@Component
public class EndExecutor implements NodeExecutor {
    @Override
    public String type() { return "end"; }

    @Override
    public StepResult enter(StepContext ctx) {
        return StepResult.Completed.of("ok");
    }
}
