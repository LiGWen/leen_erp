package com.leen.erp.common;

import org.springframework.http.HttpStatus;

public class BizException extends RuntimeException {
    private final int code;
    private final HttpStatus status;

    public BizException(String message) {
        this(400, HttpStatus.BAD_REQUEST, message);
    }

    public BizException(int code, HttpStatus status, String message) {
        super(message);
        this.code = code;
        this.status = status;
    }

    public static BizException notFound(String message) {
        return new BizException(404, HttpStatus.NOT_FOUND, message);
    }

    public static BizException conflict(String message) {
        return new BizException(409, HttpStatus.CONFLICT, message);
    }

    public static BizException forbidden(String message) {
        return new BizException(403, HttpStatus.FORBIDDEN, message);
    }

    public int getCode() {
        return code;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
