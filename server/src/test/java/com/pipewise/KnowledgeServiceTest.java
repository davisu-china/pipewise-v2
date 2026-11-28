package com.pipewise;

import com.pipewise.knowledge.KnowledgeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class KnowledgeServiceTest {

    @Autowired KnowledgeService kb;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void reset() {
        jdbc.execute("TRUNCATE kb_base, kb_document, kb_chunk RESTART IDENTITY CASCADE");
    }

    @Test
    void chunksAndRetrievesByKeyword() {
        kb.create("policy", "合同管理办法", null);
        kb.addDocument("policy", "付款条款", """
                第五条 付款条款。单笔合同金额超过 50 万元的，付款周期不得超过 90 日。

                第六条 违约责任。违约金比例一般不超过合同总额的 20%。

                第七条 争议解决。管辖地优先约定为企业所在地法院。
                """);

        var hits = kb.retrieve("policy", "付款周期 违约", 3);
        assertThat(hits).isNotEmpty();
        assertThat(hits.get(0).text()).contains("付款");
        assertThat(hits.get(0).score()).isGreaterThan(0);
    }

    @Test
    void splitKeepsChunksUnderLimit() {
        kb.create("policy2", "测试", null);
        String content = "段落一。".repeat(300) + "\n\n" + "段落二。".repeat(300);
        kb.addDocument("policy2", "长文", content);
        var hits = kb.retrieve("policy2", "段落", 50);
        assertThat(hits).isNotEmpty();
        assertThat(hits).allSatisfy(h -> assertThat(h.text().length()).isLessThanOrEqualTo(600));
    }
}
