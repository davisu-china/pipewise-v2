package com.pipewise.engine;

import com.googlecode.aviator.AviatorEvaluator;
import com.googlecode.aviator.AviatorEvaluatorInstance;
import com.googlecode.aviator.Expression;
import com.pipewise.common.ApiException;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * 表达式引擎：Aviator + 白名单式沙箱。
 * 业务代码只依赖本类，方便整体替换实现（见 42 章 Q6）。
 */
@org.springframework.stereotype.Component
public class ExpressionEngine {

    private static final Pattern FORBIDDEN = Pattern.compile(
            "(^|[^a-zA-Z_])(for|while|let|def|fn|lambda|import|require|new|class)([^a-zA-Z_]|$)|;|\\bSystem\\b|\\bRuntime\\b");
    private static final int MAX_LENGTH = 2000;

    private final AviatorEvaluatorInstance aviator = AviatorEvaluator.newInstance();
    private final Map<String, Expression> cache = new ConcurrentHashMap<>();

    public void validate(String expression) {
        if (expression == null) return;
        if (expression.length() > MAX_LENGTH) {
            throw ApiException.invalid("EXPRESSION_TOO_LONG", "表达式超过 " + MAX_LENGTH + " 字符", expression);
        }
        if (FORBIDDEN.matcher(expression).find()) {
            throw ApiException.invalid("EXPRESSION_FORBIDDEN",
                    "表达式包含不支持的语法（只允许纯表达式，不允许循环、赋值或调用）", expression);
        }
        compile(expression);
    }

    public Object eval(String expression, Map<String, Object> env) {
        if (expression == null || expression.isBlank()) return null;
        return compile(expression).execute(env);
    }

    public boolean evalBoolean(String expression, Map<String, Object> env) {
        Object value = eval(expression, env);
        if (value instanceof Boolean b) return b;
        throw ApiException.invalid("EXPRESSION_NOT_BOOLEAN", "条件表达式结果必须是布尔值: " + expression, value);
    }

    public String evalText(String expression, Map<String, Object> env) {
        Object value = eval(expression, env);
        return value == null ? null : String.valueOf(value);
    }

    private Expression compile(String expression) {
        return cache.computeIfAbsent(expression, text -> {
            try {
                return aviator.compile(text, true);
            } catch (Exception e) {
                throw ApiException.invalid("EXPRESSION_INVALID", "表达式无法解析: " + text + " — " + e.getMessage(), null);
            }
        });
    }
}
