package com.pipewise.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.pipewise.common.ApiResponse;
import com.pipewise.engine.InstanceService;
import com.pipewise.engine.entity.Instance;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v2/instances")
public class InstanceController {

    private final InstanceService service;

    public InstanceController(InstanceService service) {
        this.service = service;
    }

    public record Start(String definitionKey, Integer version, String businessKey,
                        String title, String initiator, JsonNode variables) {}

    @PostMapping
    public ApiResponse<Instance> start(@RequestBody Start body) {
        return ApiResponse.ok(service.start(body.definitionKey(), body.version(), body.businessKey(),
                body.title(), body.initiator(), body.variables()));
    }

    @GetMapping
    public ApiResponse<List<Instance>> list(@RequestParam(required = false) String definitionKey,
                                            @RequestParam(required = false) String status,
                                            @RequestParam(required = false) String initiator) {
        return ApiResponse.ok(service.list(definitionKey, status, initiator));
    }

    @GetMapping("/{id}")
    public ApiResponse<Map<String, Object>> detail(@PathVariable String id) {
        return ApiResponse.ok(service.detail(id));
    }

    @PostMapping("/{id}/terminate")
    public ApiResponse<Void> terminate(@PathVariable String id,
                                       @RequestHeader(value = "X-User", required = false) String user,
                                       @RequestBody(required = false) Map<String, String> body) {
        service.terminate(id, user == null ? "admin" : user, body == null ? null : body.get("reason"));
        return ApiResponse.ok();
    }

    @PostMapping("/{id}/withdraw")
    public ApiResponse<Void> withdraw(@PathVariable String id,
                                      @RequestHeader(value = "X-User", required = false) String user) {
        service.withdraw(id, user == null ? "admin" : user);
        return ApiResponse.ok();
    }
}
