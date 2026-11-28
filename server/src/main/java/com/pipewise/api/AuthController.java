package com.pipewise.api;

import com.pipewise.auth.AuthService;
import com.pipewise.common.ApiResponse;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v2/auth")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    public record Login(String username, String password) {}

    @PostMapping("/login")
    public ApiResponse<Map<String, Object>> login(@RequestBody Login body) {
        AuthService.LoginResult result = auth.login(body.username(), body.password());
        return ApiResponse.ok(Map.of(
                "token", result.token(),
                "username", result.username(),
                "displayName", result.displayName(),
                "roles", result.roles()
        ));
    }
}
