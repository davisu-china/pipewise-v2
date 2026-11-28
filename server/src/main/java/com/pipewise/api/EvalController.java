package com.pipewise.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.pipewise.ai.EvalService;
import com.pipewise.common.ApiResponse;
import com.pipewise.engine.entity.EvalCase;
import com.pipewise.engine.entity.EvalDataset;
import com.pipewise.engine.entity.EvalResult;
import com.pipewise.engine.entity.EvalRun;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v2")
public class EvalController {

    private final EvalService service;

    public EvalController(EvalService service) {
        this.service = service;
    }

    public record Dataset(String name) {}
    public record CaseBody(JsonNode input, JsonNode expected, String source) {}

    @GetMapping("/agents/{key}/datasets")
    public ApiResponse<List<EvalDataset>> datasets(@PathVariable String key) {
        return ApiResponse.ok(service.datasets(key));
    }

    @PostMapping("/agents/{key}/datasets")
    public ApiResponse<EvalDataset> createDataset(@PathVariable String key, @RequestBody Dataset body) {
        return ApiResponse.ok(service.createDataset(key, body.name()));
    }

    @GetMapping("/datasets/{id}/cases")
    public ApiResponse<List<EvalCase>> cases(@PathVariable Long id) {
        return ApiResponse.ok(service.cases(id));
    }

    @PostMapping("/datasets/{id}/cases")
    public ApiResponse<EvalCase> addCase(@PathVariable Long id, @RequestBody CaseBody body) {
        return ApiResponse.ok(service.addCase(id, body.input(), body.expected(), body.source()));
    }

    @PostMapping("/agents/{key}/eval-runs")
    public ApiResponse<EvalRun> run(@PathVariable String key, @RequestBody Map<String, Object> body,
                                    @RequestHeader(value = "X-User", required = false) String user) {
        Long datasetId = Long.valueOf(String.valueOf(body.get("datasetId")));
        return ApiResponse.ok(service.run(key, datasetId, user));
    }

    @GetMapping("/agents/{key}/eval-runs")
    public ApiResponse<List<EvalRun>> runs(@PathVariable String key) {
        return ApiResponse.ok(service.runs(key));
    }

    @GetMapping("/eval-runs/{id}")
    public ApiResponse<Map<String, Object>> detail(@PathVariable Long id) {
        EvalRun run = service.runDetail(id);
        List<EvalResult> results = service.results(id);
        return ApiResponse.ok(Map.of("run", run, "results", results));
    }
}
