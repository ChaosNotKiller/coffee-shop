package com.xingchen.coffeeshop.common;

//业务异常交给GlobalExceptionHandler统一转成 JSON
public class BizException extends RuntimeException {

    private final int code;

    public BizException(String msg) {
        this(400, msg);
    }

    public BizException(int code, String msg) {
        super(msg);
        this.code = code;
    }

    public int getCode() {
        return code;
    }
}