package com.pipewise.api;

import com.pipewise.ai.CopilotService;
import com.pipewise.common.ApiResponse;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v2/copilot")
public class CopilotController {

    private final CopilotService service;

    public CopilotController(CopilotService service) {
        this.service = service;
    }

    public record Generate(String description, String key) {}

    @PostMapping("/flows:generate")
    public ApiResponse<Map<String, Object>> generate(@RequestBody Generate body) {
        CopilotService.Result result = service.generate(body.description());
        return ApiResponse.ok(Map.of(
                "schema", result.schema(),
                "errors", result.errors(),
                "source", result.source(),
                "valid", result.errors().isEmpty()
        ));
    }
}
