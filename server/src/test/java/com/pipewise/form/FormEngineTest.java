package com.pipewise.form;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pipewise.common.ApiException;
import com.pipewise.common.Json;
import com.pipewise.engine.ExpressionEngine;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FormEngineTest {

    private final FormEngine engine = new FormEngine(new ExpressionEngine());

    private final JsonNode form = Json.parse("""
            {
              "fields": [
                {"key":"amount","type":"money","label":"金额","required":true},
                {"key":"invoiceNo","type":"text","label":"发票号"},
                {"key":"secret","type":"text","label":"账号"},
                {"key":"items","type":"subform","label":"明细","maxRows":2,
                 "columns":[{"key":"name","type":"text","label":"名称","required":true}]},
                {"key":"tax","type":"computed","label":"税额","expr":"data.amount * 0.06"}
              ],
              "rules":[{"target":"invoiceNo","when":"data.amount > 1000","do":{"required":true}}],
              "permissions":{"secret":"HIDDEN"}
            }
            """);

    @Test
    void hiddenFieldIsNotExposed() {
        ObjectNode resolved = engine.resolve(form, Map.of());
        String keys = resolved.get("fields").toString();
        assertThat(keys).doesNotContain("secret");
    }

    @Test
    void hiddenFieldSubmissionIsDropped() {
        JsonNode input = Json.parse("""
                {"amount": 100, "secret": "1234567890"}
                """);
        ObjectNode data = engine.validate(form, input, Map.of());
        assertThat(data.has("secret")).isFalse();
        assertThat(data.get("amount").asDouble()).isEqualTo(100.0);
    }

    @Test
    void computedFieldIsRecalculatedServerSide() {
        JsonNode input = Json.parse("""
                {"amount": 5000, "invoiceNo": "INV-1", "tax": 99999}
                """);
        ObjectNode data = engine.validate(form, input, Map.of());
        assertThat(data.get("tax").asDouble()).isCloseTo(300.0, within());
    }

    @Test
    void ruleMakesFieldRequiredByCondition() {
        JsonNode input = Json.parse("""
                {"amount": 5000}
                """);
        assertThatThrownBy(() -> engine.validate(form, input, Map.of()))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).code()).isEqualTo("FORM_INVALID"))
                .hasMessageContaining("表单校验失败");
    }

    @Test
    void requiredFieldMissingIsRejected() {
        JsonNode input = Json.parse("""
                {"invoiceNo": "x"}
                """);
        assertThatThrownBy(() -> engine.validate(form, input, Map.of()))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).details().toString()).contains("金额"));
    }

    @Test
    void subformRowLimitIsEnforced() {
        JsonNode input = Json.parse("""
                {"amount": 10, "invoiceNo": "x",
                 "items": [{"name":"a"},{"name":"b"},{"name":"c"}]}
                """);
        assertThatThrownBy(() -> engine.validate(form, input, Map.of()))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).details().toString()).contains("最多 2 行"));
    }

    @Test
    void subformRowErrorCarriesRowAndColumn() {
        JsonNode input = Json.parse("""
                {"amount": 10, "invoiceNo": "x", "items": [{"name":""}]}
                """);
        assertThatThrownBy(() -> engine.validate(form, input, Map.of()))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).details().toString()).contains("第 1 行"));
    }

    @Test
    void readonlyFieldKeepsServerValue() {
        JsonNode readonlyForm = Json.parse("""
                {"fields":[{"key":"amount","type":"money","label":"金额"}],
                 "permissions":{"amount":"READONLY"}}
                """);
        JsonNode input = Json.parse("""
                {"amount": 999}
                """);
        ObjectNode data = engine.validate(readonlyForm, input, Map.of("amount", Json.valueToTree(100)));
        assertThat(data.get("amount").asDouble()).isEqualTo(100.0);
    }

    private org.assertj.core.data.Offset<Double> within() {
        return org.assertj.core.data.Offset.offset(0.001);
    }
}
