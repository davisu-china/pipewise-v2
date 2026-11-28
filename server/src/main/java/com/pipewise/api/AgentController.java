package com.pipewise.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.pipewise.ai.AgentRuntime;
import com.pipewise.ai.AgentService;
import com.pipewise.common.ApiResponse;
import com.pipewise.engine.entity.Agent;
import com.pipewise.engine.entity.AgentVersion;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v2/agents")
public class AgentController {

    private final AgentService service;

    public AgentController(AgentService service) {
        this.service = service;
    }

    public record Create(String key, String name, String type, String description, JsonNode spec) {}
    public record SaveDraft(JsonNode spec, Integer draftRev) {}
    public record Test(JsonNode input) {}
    public record Publish(Boolean waive, String waiveReason) {}

    @GetMapping
    public ApiResponse<List<Agent>> list() {
        return ApiResponse.ok(service.list());
    }

    @PostMapping
    public ApiResponse<Agent> create(@RequestBody Create body) {
        return ApiResponse.ok(service.create(body.key(), body.name(), body.type(), body.description(), body.spec()));
    }

    @GetMapping("/{key}")
    public ApiResponse<Map<String, Object>> get(@PathVariable String key) {
        return ApiResponse.ok(Map.of("agent", service.get(key), "versions", service.versions(key)));
    }

    @PutMapping("/{key}/draft")
    public ApiResponse<Agent> saveDraft(@PathVariable String key, @RequestBody SaveDraft body) {
        return ApiResponse.ok(service.saveDraft(key, body.spec(), body.draftRev() == null ? 0 : body.draftRev()));
    }

    @PostMapping("/{key}/test")
    public ApiResponse<Map<String, Object>> test(@PathVariable String key, @RequestBody(required = false) Test body) {
        AgentRuntime.Result result = service.test(key, body == null ? null : body.input());
        return ApiResponse.ok(Map.of("output", result.output() == null ? Map.of() : result.output(),
                "confidence", result.confidence(), "cost", result.cost(),
                "latencyMs", result.latencyMs(), "errorCode", result.errorCode() == null ? "" : result.errorCode()));
    }

    @PostMapping("/{key}/publish")
    public ApiResponse<AgentVersion> publish(@PathVariable String key,
                                             @RequestBody(required = false) Publish body,
                                             @RequestHeader(value = "X-User", required = false) String user) {
        boolean waive = body != null && Boolean.TRUE.equals(body.waive());
        return ApiResponse.ok(service.publish(key, user, waive, body == null ? null : body.waiveReason()));
    }

    @GetMapping("/{key}/versions")
    public ApiResponse<List<AgentVersion>> versions(@PathVariable String key) {
        return ApiResponse.ok(service.versions(key));
    }
}
