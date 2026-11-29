package com.danghang.store;

/**
 * 数据读写、解析或校验失败时抛出，消息可直接展示给用户。
 */
public class DataException extends Exception {

    private static final long serialVersionUID = 1L;

    public DataException(String message) {
        super(message);
    }

    public DataException(String message, Throwable cause) {
        super(message, cause);
    }
}
