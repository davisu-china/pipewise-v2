package com.pipewise.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.pipewise.common.ApiResponse;
import com.pipewise.engine.DefinitionService;
import com.pipewise.engine.entity.Definition;
import com.pipewise.engine.entity.DefinitionVersion;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v2/definitions")
public class DefinitionController {

    private final DefinitionService service;

    public DefinitionController(DefinitionService service) {
        this.service = service;
    }

    public record SaveDraft(String name, String description, JsonNode schema, Integer draftRev) {}

    @GetMapping
    public ApiResponse<List<Definition>> list() {
        return ApiResponse.ok(service.list());
    }

    @GetMapping("/{key}")
    public ApiResponse<Map<String, Object>> get(@PathVariable String key) {
        Definition definition = service.get(key);
        return ApiResponse.ok(Map.of("definition", definition, "versions", service.versions(key)));
    }

    @PutMapping("/{key}/draft")
    public ApiResponse<Definition> saveDraft(@PathVariable String key, @RequestBody SaveDraft body,
                                             @RequestHeader(value = "X-User", required = false) String user) {
        int rev = body.draftRev() == null ? 0 : body.draftRev();
        return ApiResponse.ok(service.saveDraft(key, body.name(), body.description(), body.schema(), rev));
    }

    @PostMapping("/{key}/validate")
    public ApiResponse<Map<String, Object>> validate(@PathVariable String key) {
        var errors = service.validate(key);
        return ApiResponse.ok(Map.of("valid", errors.isEmpty(), "errors", errors));
    }

    @PostMapping("/{key}/publish")
    public ApiResponse<DefinitionVersion> publish(@PathVariable String key,
                                                  @RequestHeader(value = "X-User", required = false) String user) {
        return ApiResponse.ok(service.publish(key, user));
    }

    @GetMapping("/{key}/versions")
    public ApiResponse<List<DefinitionVersion>> versions(@PathVariable String key) {
        return ApiResponse.ok(service.versions(key));
    }
}
