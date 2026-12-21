package com.agentprobe.target;

public class TargetException extends RuntimeException {
    public TargetException(String message) { super(message); }
    public TargetException(String message, Throwable cause) { super(message, cause); }
}
