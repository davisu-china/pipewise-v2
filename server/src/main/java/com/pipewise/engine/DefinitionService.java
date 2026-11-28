package com.pipewise.engine;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pipewise.common.ApiException;
import com.pipewise.common.Json;
import com.pipewise.engine.entity.Definition;
import com.pipewise.engine.entity.DefinitionVersion;
import com.pipewise.engine.mapper.DefinitionMapper;
import com.pipewise.engine.mapper.DefinitionVersionMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;

@Service
public class DefinitionService {

    private final DefinitionMapper definitionMapper;
    private final DefinitionVersionMapper versionMapper;
    private final DefinitionValidator validator;

    public DefinitionService(DefinitionMapper definitionMapper,
                             DefinitionVersionMapper versionMapper,
                             DefinitionValidator validator) {
        this.definitionMapper = definitionMapper;
        this.versionMapper = versionMapper;
        this.validator = validator;
    }

    public List<Definition> list() {
        return definitionMapper.selectList(new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Definition>()
                .orderByDesc("updated_at"));
    }

    public Definition get(String key) {
        Definition d = definitionMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Definition>().eq("key", key));
        if (d == null) throw ApiException.notFound("流程定义 " + key);
        return d;
    }

    @Transactional
    public Definition saveDraft(String key, String name, String description, JsonNode schema, int draftRev) {
        Definition existing = definitionMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Definition>().eq("key", key));
        if (existing == null) {
            if (name == null || name.isBlank()) throw ApiException.badRequest("新建流程需要 name");
            Definition d = new Definition();
            d.setKey(key);
            d.setName(name);
            d.setDescription(description);
            d.setDraftSchema(schema == null ? emptyFlow(key, name) : schema);
            d.setDraftRev(0);
            d.setCreatedAt(java.time.OffsetDateTime.now());
            d.setUpdatedAt(java.time.OffsetDateTime.now());
            definitionMapper.insert(d);
            return d;
        }
        if (existing.getDraftRev() != draftRev) {
            throw ApiException.conflict("DRAFT_CONFLICT", "草稿已被他人修改（当前版本 " + existing.getDraftRev() + "），请刷新");
        }
        existing.setName(name == null ? existing.getName() : name);
        existing.setDescription(description == null ? existing.getDescription() : description);
        if (schema != null) existing.setDraftSchema(schema);
        existing.setDraftRev(existing.getDraftRev() + 1);
        existing.setUpdatedAt(java.time.OffsetDateTime.now());
        definitionMapper.updateById(existing);
        return existing;
    }

    public List<String> validate(String key) {
        Definition d = get(key);
        return validator.validate(d.getDraftSchema());
    }

    @Transactional
    public DefinitionVersion publish(String key, String by) {
        Definition d = get(key);
        List<String> errors = validator.validate(d.getDraftSchema());
        if (!errors.isEmpty()) {
            throw ApiException.invalid("DEFINITION_INVALID", "流程校验未通过", errors);
        }
        int last = versionMapper.selectList(
                        new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<DefinitionVersion>()
                                .eq("definition_id", d.getId()).orderByDesc("version"))
                .stream().mapToInt(DefinitionVersion::getVersion).max().orElse(0);

        DefinitionVersion version = new DefinitionVersion();
        version.setDefinitionId(d.getId());
        version.setVersion(last + 1);
        version.setSnapshot(d.getDraftSchema());
        version.setContentHash(sha256(Json.write(d.getDraftSchema())));
        version.setPublishedBy(by == null ? "system" : by);
        versionMapper.insert(version);

        d.setDefaultVersion(version.getVersion());
        d.setUpdatedAt(java.time.OffsetDateTime.now());
        definitionMapper.updateById(d);
        return version;
    }

    public List<DefinitionVersion> versions(String key) {
        Definition d = get(key);
        return versionMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<DefinitionVersion>()
                        .eq("definition_id", d.getId()).orderByDesc("version"));
    }

    public static String sha256(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private JsonNode emptyFlow(String key, String name) {
        ObjectNode flow = Json.obj();
        flow.put("schemaVersion", "2");
        flow.put("key", key);
        flow.put("name", name);
        ObjectNode settings = Json.obj();
        settings.put("maxSteps", 500);
        settings.put("maxNodeActivations", 20);
        flow.set("settings", settings);
        flow.set("variables", Json.arr());
        var nodes = Json.arr();
        nodes.add(Json.obj().put("id", "start").put("type", "start").put("name", "开始"));
        nodes.add(Json.obj().put("id", "approve").put("type", "approval").put("name", "审批")
                .set("config", Json.obj().set("assignees", Json.arr().add("initiator"))));
        nodes.add(Json.obj().put("id", "end").put("type", "end").put("name", "结束"));
        flow.set("nodes", nodes);
        var edges = Json.arr();
        edges.add(Json.obj().put("id", "e1").put("from", "start").put("to", "approve"));
        edges.add(Json.obj().put("id", "e2").put("from", "approve").put("to", "end").put("on", "approve"));
        flow.set("edges", edges);
        return flow;
    }
}
