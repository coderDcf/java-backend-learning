package com.example.lesson01.web;

import com.example.lesson01.domain.Task;
import com.example.lesson01.domain.TaskPriority;
import com.example.lesson01.domain.TaskStatus;

import java.time.Instant;

public record TaskResponse(
        Long id,
        String title,
        String description,
        TaskStatus status,
        TaskPriority priority,
        Instant createdAt,
        Instant completedAt
) {
    static TaskResponse from(Task task) {
        return new TaskResponse(
                task.getId(),
                task.getTitle(),
                task.getDescription(),
                task.getStatus(),
                task.getPriority(),
                task.getCreatedAt(),
                task.getCompletedAt()
        );
    }
}
