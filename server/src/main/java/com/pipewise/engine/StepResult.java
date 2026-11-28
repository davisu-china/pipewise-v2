package com.pipewise.engine;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.Map;

/** 节点执行结果：完成 / 等待 / 事故（见 23.4） */
public sealed interface StepResult {

    record Completed(String outcome, Map<String, JsonNode> patch, JsonNode output) implements StepResult {
        public static Completed of(String outcome) {
            return new Completed(outcome, Map.of(), null);
        }
    }

    record Waiting(String waitKind) implements StepResult {
        public static Waiting task() { return new Waiting("TASK"); }
        public static Waiting activity() { return new Waiting("ACTIVITY"); }
        public static Waiting review() { return new Waiting("REVIEW"); }
        public static Waiting join() { return new Waiting("JOIN"); }
        public static Waiting timer() { return new Waiting("TIMER"); }
    }

    record Incident(String type, String detail) implements StepResult {
    }
}
