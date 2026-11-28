package com.pipewise.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pipewise.common.ApiException;
import com.pipewise.common.ApiResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Enumeration;
import java.util.List;

/**
 * 认证 + 粗粒度授权：
 * GET 需要登录；写操作按前缀要求角色；/auth/** 放行。
 * 认证通过后把用户名注入 X-User，控制器无需感知令牌。
 */
@Component
public class AuthFilter extends OncePerRequestFilter {

    private final TokenService tokens;
    private final ObjectMapper mapper = new ObjectMapper();

    public AuthFilter(TokenService tokens) {
        this.tokens = tokens;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return !path.startsWith("/api/") || path.startsWith("/api/v2/auth");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        String token = header != null && header.startsWith("Bearer ") ? header.substring(7) : null;

        TokenService.Principal principal;
        try {
            principal = tokens.verify(token);
            authorize(request, principal);
        } catch (ApiException e) {
            response.setStatus(e.status());
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write(mapper.writeValueAsString(
                    ApiResponse.error(e.code(), e.getMessage())));
            return;
        }

        HttpServletRequestWrapper wrapper = new HttpServletRequestWrapper(request) {
            @Override
            public String getHeader(String name) {
                if ("X-User".equalsIgnoreCase(name)) return principal.username();
                return super.getHeader(name);
            }

            @Override
            public Enumeration<String> getHeaders(String name) {
                if ("X-User".equalsIgnoreCase(name)) {
                    return java.util.Collections.enumeration(List.of(principal.username()));
                }
                return super.getHeaders(name);
            }
        };
        chain.doFilter(wrapper, response);
    }

    private void authorize(HttpServletRequest request, TokenService.Principal principal) {
        String method = request.getMethod();
        String path = request.getRequestURI();
        if ("GET".equals(method) || "HEAD".equals(method) || "OPTIONS".equals(method)) return;

        boolean adminOnly = path.startsWith("/api/v2/ops")
                || path.startsWith("/api/v2/webhooks")
                || path.startsWith("/api/v2/admin");
        if (adminOnly && !principal.has("ADMIN")) {
            throw new ApiException(403, "FORBIDDEN", "需要平台管理员权限");
        }
        boolean designOps = path.startsWith("/api/v2/definitions")
                || path.startsWith("/api/v2/copilot")
                || path.startsWith("/api/v2/agents")
                || path.startsWith("/api/v2/datasets")
                || path.startsWith("/api/v2/eval-runs")
                || path.startsWith("/api/v2/kb");
        if (designOps && !principal.has("DESIGNER")) {
            throw new ApiException(403, "FORBIDDEN", "需要设计者权限");
        }
    }
}
