package com.example.lesson01.agent.tool;

public record ToolCallEvent(
        Type type,
        ToolExecutionDetails execution
) {
    public enum Type {
        STARTED,
        COMPLETED,
        FAILED
    }
}
