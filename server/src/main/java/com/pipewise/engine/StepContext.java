package com.pipewise.engine;

import com.fasterxml.jackson.databind.JsonNode;
import com.pipewise.engine.entity.Instance;
import com.pipewise.engine.entity.NodeInstance;
import com.pipewise.engine.entity.Token;
import com.pipewise.model.FlowDefinition;
import com.pipewise.model.FlowDefinition.NodeDef;

import java.util.Map;

/** 节点执行上下文：只读输入 + 有限的能力（通过 support 暴露） */
public class StepContext {

    public final Instance instance;
    public final FlowDefinition flow;
    public final NodeDef node;
    public final NodeInstance nodeInstance;
    public final Token token;
    public final Map<String, Object> env;
    public final EngineSupport support;

    public StepContext(Instance instance, FlowDefinition flow, NodeDef node,
                       NodeInstance nodeInstance, Token token,
                       Map<String, Object> env, EngineSupport support) {
        this.instance = instance;
        this.flow = flow;
        this.node = node;
        this.nodeInstance = nodeInstance;
        this.token = token;
        this.env = env;
        this.support = support;
    }

    public JsonNode config() {
        return node.config() == null ? com.pipewise.common.Json.EMPTY_OBJECT : node.config();
    }

    public String cfgText(String field, String def) {
        return com.pipewise.common.Json.text(config(), field, def);
    }

    public int cfgInt(String field, int def) {
        return com.pipewise.common.Json.intVal(config(), field, def);
    }

    public JsonNode cfg(String field) {
        return config().get(field);
    }

    public Object eval(String expression) {
        return support.expressions().eval(expression, env);
    }

    public boolean evalBool(String expression, boolean def) {
        if (expression == null || expression.isBlank()) return def;
        return support.expressions().evalBoolean(expression, env);
    }
}
