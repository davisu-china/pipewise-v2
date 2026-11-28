package com.pipewise.engine.node;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pipewise.common.Json;
import com.pipewise.engine.EngineSupport;
import com.pipewise.engine.StepContext;
import com.pipewise.engine.StepResult;
import org.springframework.stereotype.Component;

/** 服务节点：把 HTTP 调用放到活动通道，和 AI 节点共用同一套异步机制 */
@Component
public class ServiceExecutor implements NodeExecutor {

    @Override
    public String type() { return "service"; }

    @Override
    public StepResult enter(StepContext ctx) {
        String url = ctx.cfgText("url", null);
        if (url == null) {
            return new StepResult.Incident("SERVICE_URL_MISSING", "服务节点未配置 url");
        }
        ObjectNode payload = Json.obj();
        payload.put("nodeInstanceId", ctx.nodeInstance.getId());
        payload.put("url", url);
        payload.put("method", ctx.cfgText("method", "GET").toUpperCase());
        JsonNode body = ctx.cfg("body");
        if (body != null) payload.put("body", ctx.eval(body.asText()).toString());
        payload.put("timeoutMs", ctx.cfgInt("timeoutMs", 10000));
        JsonNode headers = ctx.cfg("headers");
        if (headers != null && headers.isObject()) payload.set("headers", headers);

        ctx.support.enqueue(EngineSupport.LANE_ACTIVITY, "RUN_HTTP", ctx.instance.getId(),
                ctx.nodeInstance.getId(), payload);
        return StepResult.Waiting.activity();
    }
}
