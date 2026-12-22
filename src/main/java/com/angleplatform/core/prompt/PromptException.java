package com.angleplatform.core.prompt;

public class PromptException extends Exception {

    public PromptException(String message) {
        super(message);
    }

    public PromptException(String message, Throwable cause) {
        super(message, cause);
    }
}
