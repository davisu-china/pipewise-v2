package com.pipewise.ai;

import com.fasterxml.jackson.databind.JsonNode;

/** 模型供应商协议适配（28.2） */
public interface ModelProvider {

    String name();

    ModelResponse complete(ModelRequest request);

    record ModelRequest(String model, String system, String user,
                        int maxOutputTokens, double temperature, JsonNode input) {}

    record ModelResponse(String content, int inputTokens, int outputTokens, String model) {}

    class ModelException extends RuntimeException {
        private final boolean retryable;

        public ModelException(String message, boolean retryable) {
            super(message);
            this.retryable = retryable;
        }

        public boolean retryable() { return retryable; }
    }
}
