package com.zhongkao.admission.support;

import org.springframework.http.HttpStatus;

public final class Exceptions {
    private Exceptions() {
    }

    public static ApiException invalid(String message, Object details) {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_INPUT", message, details);
    }

    public static ApiException notFound(String message) {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", message);
    }

    public static ApiException conflict(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }

    public static ApiException notImplemented(String message) {
        return new ApiException(HttpStatus.NOT_IMPLEMENTED, "NOT_IMPLEMENTED", message);
    }
}
