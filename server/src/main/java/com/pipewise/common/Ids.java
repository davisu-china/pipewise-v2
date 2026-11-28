package com.pipewise.common;

import java.security.SecureRandom;

public final class Ids {

    private static final String ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";
    private static final SecureRandom RANDOM = new SecureRandom();

    private Ids() {}

    /** 可排序的实例 ID：时间前缀 + 随机后缀 */
    public static String instanceId() {
        long time = System.currentTimeMillis();
        StringBuilder sb = new StringBuilder("inst_");
        for (int i = 9; i >= 0; i--) {
            sb.append(ALPHABET.charAt((int) ((time >>> (i * 5)) & 31)));
        }
        for (int i = 0; i < 8; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(32)));
        }
        return sb.toString();
    }

    public static String shortId(String prefix) {
        StringBuilder sb = new StringBuilder(prefix);
        for (int i = 0; i < 12; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(32)));
        }
        return sb.toString();
    }
}
