package com.pipewise.api;

import com.pipewise.common.ApiResponse;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v2")
public class AuthController {

    @GetMapping("/me")
    public ApiResponse<Map<String, Object>> me(@RequestHeader(value = "X-User", required = false) String user) {
        String id = user == null || user.isBlank() ? "admin" : user;
        return ApiResponse.ok(Map.of("id", id, "name", id, "roles", List.of("admin", "designer", "approver")));
    }

    @PostMapping("/login")
    public ApiResponse<Map<String, Object>> login(@RequestBody Map<String, String> body) {
        String username = body.getOrDefault("username", "admin");
        return ApiResponse.ok(Map.of("id", username, "name", username, "roles", List.of("admin")));
    }
}
