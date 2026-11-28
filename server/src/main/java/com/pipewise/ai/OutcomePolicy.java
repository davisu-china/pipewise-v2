package com.pipewise.ai;

/** AI 节点结局判定（10.3）：纯函数，顺序固定，模型无权自行声明通过 */
public final class OutcomePolicy {

    public record Decision(String outcome, String reasonCode) {}

    private OutcomePolicy() {}

    public static Decision decide(boolean error, double confidence, double threshold, boolean forcedReview) {
        if (error) return new Decision("failed", "MODEL_UNAVAILABLE");
        if (forcedReview) return new Decision("need_human", "FORCED_REVIEW");
        if (confidence < threshold) return new Decision("need_human", "LOW_CONFIDENCE");
        return new Decision("ok", null);
    }
}
