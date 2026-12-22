package com.angleplatform.core;

/**
 * YAML 解析或路径校验失败时抛出，消息可直接展示给用户。
 */
public class ScaffoldException extends Exception {

    public ScaffoldException(String message) {
        super(message);
    }

    public ScaffoldException(String message, Throwable cause) {
        super(message, cause);
    }
}
