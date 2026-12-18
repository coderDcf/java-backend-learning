package com.example.lesson01.agent.web;

public record ChatStreamEvent(
        String type,
        String content,
        String sessionId,
        String taskId
) {
    public static ChatStreamEvent delta(String content, String sessionId, String taskId) {
        return new ChatStreamEvent("message.delta", content, sessionId, taskId);
    }

    public static ChatStreamEvent completed(String sessionId, String taskId) {
        return new ChatStreamEvent("message.completed", "", sessionId, taskId);
    }

    public static ChatStreamEvent error(String message, String sessionId, String taskId) {
        return new ChatStreamEvent("error", message, sessionId, taskId);
    }
}
