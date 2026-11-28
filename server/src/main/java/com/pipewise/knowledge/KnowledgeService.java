package com.pipewise.knowledge;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pipewise.common.ApiException;
import com.pipewise.engine.entity.KbBase;
import com.pipewise.engine.entity.KbChunk;
import com.pipewise.engine.entity.KbDocument;
import com.pipewise.engine.mapper.KbBaseMapper;
import com.pipewise.engine.mapper.KbChunkMapper;
import com.pipewise.engine.mapper.KbDocumentMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 知识检索（13 章 MVP）：按段落切分、bigram 关键词打分。
 * 向量检索留给 KnowledgeProvider 的下一版实现，接口在这里收敛。
 */
@Service
public class KnowledgeService {

    private static final int CHUNK_SIZE = 480;
    private static final int MAX_CHUNKS_PER_DOC = 200;

    private final KbBaseMapper kbMapper;
    private final KbDocumentMapper docMapper;
    private final KbChunkMapper chunkMapper;

    public KnowledgeService(KbBaseMapper kbMapper, KbDocumentMapper docMapper, KbChunkMapper chunkMapper) {
        this.kbMapper = kbMapper;
        this.docMapper = docMapper;
        this.chunkMapper = chunkMapper;
    }

    public record Hit(Long docId, String title, int seq, String text, double score) {}

    public List<KbBase> list() {
        return kbMapper.selectList(new QueryWrapper<KbBase>().orderByDesc("id"));
    }

    @Transactional
    public KbBase create(String key, String name, String description) {
        if (kbMapper.selectOne(new QueryWrapper<KbBase>().eq("key", key)) != null) {
            throw ApiException.conflict("KB_EXISTS", "知识库已存在: " + key);
        }
        KbBase kb = new KbBase();
        kb.setKey(key);
        kb.setName(name == null ? key : name);
        kb.setDescription(description);
        kb.setCreatedAt(OffsetDateTime.now());
        kbMapper.insert(kb);
        return kb;
    }

    public List<KbDocument> documents(String key) {
        KbBase kb = require(key);
        return docMapper.selectList(new QueryWrapper<KbDocument>().eq("kb_id", kb.getId()).orderByDesc("id"));
    }

    @Transactional
    public KbDocument addDocument(String key, String title, String content) {
        KbBase kb = require(key);
        if (content == null || content.isBlank()) throw ApiException.badRequest("文档内容不能为空");

        KbDocument doc = new KbDocument();
        doc.setKbId(kb.getId());
        doc.setTitle(title == null ? "未命名文档" : title);
        doc.setContent(content);
        doc.setStatus("READY");
        doc.setCreatedAt(OffsetDateTime.now());
        docMapper.insert(doc);

        List<String> chunks = split(content);
        int seq = 0;
        for (String text : chunks) {
            KbChunk chunk = new KbChunk();
            chunk.setKbId(kb.getId());
            chunk.setDocId(doc.getId());
            chunk.setSeq(seq++);
            chunk.setTitle(doc.getTitle());
            chunk.setText(text);
            chunk.setTokens(text.length());
            chunkMapper.insert(chunk);
        }
        return doc;
    }

    public List<Hit> retrieve(String kbKey, String query, int topK) {
        KbBase kb = require(kbKey);
        List<KbChunk> chunks = chunkMapper.selectList(new QueryWrapper<KbChunk>()
                .eq("kb_id", kb.getId()).last("LIMIT 5000"));
        Set<String> grams = grams(query);
        if (grams.isEmpty()) return List.of();

        List<Hit> hits = new ArrayList<>();
        for (KbChunk chunk : chunks) {
            int matched = 0;
            for (String gram : grams) if (chunk.getText().contains(gram)) matched++;
            if (matched > 0) {
                hits.add(new Hit(chunk.getDocId(), chunk.getTitle(), chunk.getSeq(), chunk.getText(),
                        (double) matched / grams.size()));
            }
        }
        hits.sort(Comparator.comparingDouble(Hit::score).reversed());
        return hits.stream().limit(Math.max(1, topK)).toList();
    }

    private KbBase require(String key) {
        KbBase kb = kbMapper.selectOne(new QueryWrapper<KbBase>().eq("key", key));
        if (kb == null) throw ApiException.notFound("知识库 " + key);
        return kb;
    }

    /** 段落优先切分，单块不超过 CHUNK_SIZE 字符 */
    List<String> split(String content) {
        List<String> result = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String paragraph : content.split("\\n\\s*\\n")) {
            String text = paragraph.trim();
            if (text.isEmpty()) continue;
            if (current.length() + text.length() > CHUNK_SIZE && current.length() > 0) {
                result.add(current.toString().trim());
                current.setLength(0);
            }
            while (text.length() > CHUNK_SIZE) {
                result.add(text.substring(0, CHUNK_SIZE));
                text = text.substring(CHUNK_SIZE);
            }
            if (current.length() > 0) current.append("\n\n");
            current.append(text);
            if (result.size() >= MAX_CHUNKS_PER_DOC) break;
        }
        if (current.length() > 0) result.add(current.toString().trim());
        return result;
    }

    /** 中文用二元组、英文用单词，作为检索词 */
    static Set<String> grams(String query) {
        Set<String> grams = new LinkedHashSet<>();
        if (query == null) return grams;
        for (String token : query.toLowerCase().split("[^\\p{L}\\p{N}]+")) {
            if (token.isBlank()) continue;
            if (token.length() <= 2) {
                grams.add(token);
            } else if (token.matches("^[a-z0-9]+$")) {
                grams.add(token);
            } else {
                for (int i = 0; i + 2 <= token.length(); i++) grams.add(token.substring(i, i + 2));
            }
        }
        return new HashSet<>(grams).isEmpty() ? grams : new LinkedHashSet<>(grams);
    }
}
