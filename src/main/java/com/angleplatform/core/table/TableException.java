package com.angleplatform.core.table;

public class TableException extends Exception {

    public TableException(String message) {
        super(message);
    }

    public TableException(String message, Throwable cause) {
        super(message, cause);
    }
}
