package com.pipewise.engine.node;

import com.pipewise.engine.StepContext;
import com.pipewise.engine.StepResult;

/** 每种节点类型一个执行器（23.4） */
public interface NodeExecutor {

    String type();

    StepResult enter(StepContext ctx);
}
