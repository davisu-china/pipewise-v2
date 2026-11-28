package com.pipewise.api;

import com.pipewise.common.ApiResponse;
import com.pipewise.engine.entity.KbBase;
import com.pipewise.engine.entity.KbDocument;
import com.pipewise.knowledge.KnowledgeService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v2/kb")
public class KnowledgeController {

    private final KnowledgeService service;

    public KnowledgeController(KnowledgeService service) {
        this.service = service;
    }

    public record Create(String key, String name, String description) {}
    public record Doc(String title, String content) {}
    public record Query(String query, Integer topK) {}

    @GetMapping
    public ApiResponse<List<KbBase>> list() {
        return ApiResponse.ok(service.list());
    }

    @PostMapping
    public ApiResponse<KbBase> create(@RequestBody Create body) {
        return ApiResponse.ok(service.create(body.key(), body.name(), body.description()));
    }

    @GetMapping("/{key}/documents")
    public ApiResponse<List<KbDocument>> documents(@PathVariable String key) {
        return ApiResponse.ok(service.documents(key));
    }

    @PostMapping("/{key}/documents")
    public ApiResponse<KbDocument> addDocument(@PathVariable String key, @RequestBody Doc body) {
        return ApiResponse.ok(service.addDocument(key, body.title(), body.content()));
    }

    @PostMapping("/{key}/retrieve")
    public ApiResponse<Map<String, Object>> retrieve(@PathVariable String key, @RequestBody Query body) {
        var hits = service.retrieve(key, body.query(), body.topK() == null ? 5 : body.topK());
        return ApiResponse.ok(Map.of("hits", hits, "count", hits.size()));
    }
}
