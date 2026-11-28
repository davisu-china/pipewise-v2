package com.pipewise.api;

import com.pipewise.common.ApiResponse;
import com.pipewise.engine.WebhookService;
import com.pipewise.engine.entity.EventOutbox;
import com.pipewise.engine.entity.WebhookDelivery;
import com.pipewise.engine.entity.WebhookSubscription;
import com.pipewise.engine.mapper.EventOutboxMapper;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v2/webhooks")
public class WebhookController {

    private final WebhookService service;
    private final EventOutboxMapper outboxMapper;

    public WebhookController(WebhookService service, EventOutboxMapper outboxMapper) {
        this.service = service;
        this.outboxMapper = outboxMapper;
    }

    public record Create(String url, String secret, List<String> eventTypes) {}

    @GetMapping
    public ApiResponse<List<WebhookSubscription>> list() {
        return ApiResponse.ok(service.list());
    }

    @PostMapping
    public ApiResponse<WebhookSubscription> create(@RequestBody Create body) {
        return ApiResponse.ok(service.create(body.url(), body.secret(), body.eventTypes()));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ApiResponse.ok();
    }

    @GetMapping("/deliveries")
    public ApiResponse<List<WebhookDelivery>> deliveries(@RequestParam(required = false) Long subscriptionId) {
        return ApiResponse.ok(service.recentDeliveries(subscriptionId));
    }

    @GetMapping("/events")
    public ApiResponse<Map<String, Object>> events() {
        return ApiResponse.ok(Map.of(
                "recent", outboxMapper.selectList(new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<EventOutbox>()
                        .orderByDesc("id").last("LIMIT 50")),
                "pending", outboxMapper.selectCount(new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<EventOutbox>()
                        .eq("status", "PENDING"))
        ));
    }
}
