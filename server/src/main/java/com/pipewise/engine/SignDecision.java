package com.pipewise.engine;

/**
 * 签核裁决：任务与会话分离，三种模式共用一个函数（见 8.4）。
 * 纯函数，无副作用。
 */
public final class SignDecision {

    public enum Status { PENDING, APPROVED, REJECTED }

    private SignDecision() {}

    public static Status decide(String mode, int expected, int approved, int rejected) {
        String m = mode == null ? "ANY" : mode.toUpperCase();
        return switch (m) {
            case "RACE" -> rejected > 0 ? Status.REJECTED
                    : approved > 0 ? Status.APPROVED
                    : Status.PENDING;
            case "ALL" -> rejected > 0 ? Status.REJECTED
                    : approved >= expected ? Status.APPROVED
                    : Status.PENDING;
            default -> {  // ANY
                if (approved > 0) yield Status.APPROVED;
                yield rejected >= expected ? Status.REJECTED : Status.PENDING;
            }
        };
    }
}
