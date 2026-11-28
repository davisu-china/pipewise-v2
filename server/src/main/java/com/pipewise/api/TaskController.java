package com.pipewise.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.pipewise.common.ApiResponse;
import com.pipewise.engine.TaskService;
import com.pipewise.engine.entity.Task;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v2/tasks")
public class TaskController {

    private final TaskService service;

    public TaskController(TaskService service) {
        this.service = service;
    }

    public record Complete(Integer version, String verdict, String comment, JsonNode formData) {}
    public record Review(String action, JsonNode output, String comment) {}
    public record Transfer(String to, String comment) {}
    public record AddSign(String assignee) {}
    public record Return(String reason) {}

    @GetMapping
    public ApiResponse<List<Task>> list(@RequestParam(required = false) String assignee,
                                        @RequestParam(required = false) String status) {
        return ApiResponse.ok(service.list(assignee, status));
    }

    @GetMapping("/{id}")
    public ApiResponse<Map<String, Object>> detail(@PathVariable Long id) {
        return ApiResponse.ok(service.detail(id));
    }

    @PostMapping("/{id}/complete")
    public ApiResponse<Task> complete(@PathVariable Long id, @RequestBody Complete body,
                                      @RequestHeader(value = "X-User", required = false) String user) {
        return ApiResponse.ok(service.complete(id, body.version() == null ? 0 : body.version(),
                body.verdict(), body.comment(), body.formData(), user == null ? "admin" : user));
    }

    @PostMapping("/{id}/transfer")
    public ApiResponse<Task> transfer(@PathVariable Long id, @RequestBody Transfer body,
                                      @RequestHeader(value = "X-User", required = false) String user) {
        return ApiResponse.ok(service.transfer(id, body.to(), user == null ? "admin" : user, body.comment()));
    }

    @PostMapping("/{id}/add-sign")
    public ApiResponse<Task> addSign(@PathVariable Long id, @RequestBody AddSign body,
                                     @RequestHeader(value = "X-User", required = false) String user) {
        return ApiResponse.ok(service.addSign(id, body.assignee(), user == null ? "admin" : user));
    }

    @PostMapping("/{id}/return")
    public ApiResponse<Void> returnToStart(@PathVariable Long id, @RequestBody(required = false) Return body,
                                           @RequestHeader(value = "X-User", required = false) String user) {
        service.returnToStart(id, user == null ? "admin" : user, body == null ? null : body.reason());
        return ApiResponse.ok();
    }

    @PostMapping("/{id}/review")
    public ApiResponse<Task> review(@PathVariable Long id, @RequestBody Review body,
                                    @RequestHeader(value = "X-User", required = false) String user) {
        return ApiResponse.ok(service.review(id, body.action(), body.output(), body.comment(),
                user == null ? "admin" : user));
    }
}
