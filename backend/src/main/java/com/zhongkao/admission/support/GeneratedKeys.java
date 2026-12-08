package com.zhongkao.admission.support;

import org.springframework.jdbc.support.KeyHolder;

import java.util.Map;

public final class GeneratedKeys {
    private GeneratedKeys() {
    }

    public static long id(KeyHolder keyHolder) {
        Map<String, Object> keys = keyHolder.getKeys();
        if (keys == null || keys.isEmpty()) {
            throw new IllegalStateException("无法获取自增主键");
        }
        for (Map.Entry<String, Object> entry : keys.entrySet()) {
            if ("id".equalsIgnoreCase(entry.getKey()) && entry.getValue() instanceof Number number) {
                return number.longValue();
            }
        }
        if (keys.size() == 1) {
            Object value = keys.values().iterator().next();
            if (value instanceof Number number) {
                return number.longValue();
            }
        }
        for (Object value : keys.values()) {
            if (value instanceof Number number) {
                return number.longValue();
            }
        }
        throw new IllegalStateException("无法获取自增主键: " + keys);
    }
}
