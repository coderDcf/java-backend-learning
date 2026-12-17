package com.example.lesson01.domain;

import java.time.Instant;
import java.util.Objects;

public class Task {
    private Long id;
    private String title;
    private String description;
    private final Instant createdAt;
    private final TaskPriority priority;
    private Instant completedAt;
    private TaskStatus status;

    public Task(String title) {
        this(title, "");
    }

    public Task(String title, String description) {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("任务标题不能为空");
        }

        this.title = title;
        this.description = description;
        this.status = TaskStatus.TODO;
        this.priority = TaskPriority.MEDIUM;
        this.createdAt = Instant.now();
    }

    public void start() {
        if (status != TaskStatus.TODO) {
            throw new IllegalStateException("只有待办任务可以开始");
        }
        status = TaskStatus.IN_PROGRESS;
    }

    public void complete() {
        if (status != TaskStatus.IN_PROGRESS) {
            throw new IllegalStateException("只有进行中的任务可以完成");
        }
        status = TaskStatus.DONE;
        completedAt = Instant.now();
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Long getId() {
        return id;
    }

    public void assignId(long id) {
        if (id <= 0) {
            throw new IllegalArgumentException("任务 ID 必须为正数");
        }
        if (this.id != null) {
            throw new IllegalStateException("任务 ID 不能重复分配");
        }
        this.id = id;
    }

    public void updateDetails(String title, String description) {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("任务标题不能为空");
        }
        this.title = title;
        this.description = description == null ? "" : description;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public void cancel() {
        if (status != TaskStatus.TODO && status != TaskStatus.IN_PROGRESS) {
            throw new IllegalStateException("只有待办或者进行中的任务可以取消");
        }
        status = TaskStatus.CANCELLED;
    }

    public void reopen() {
        if (status != TaskStatus.DONE) {
            throw new IllegalStateException("只有已完成的任务可以重新打开");
        }
        status = TaskStatus.TODO;
        completedAt = null;
    }

    public boolean isCompleted() {
        return status == TaskStatus.DONE;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public TaskPriority getPriority() {
        return priority;
    }

    public TaskStatus getStatus() {
        return status;
    }

    @Override
    public String toString() {
        return "Task{id=%s, title='%s', description='%s', status=%s}"
                .formatted(id, title, description, status);
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }
        if (!(object instanceof Task task)) {
            return false;
        }
        return title.equals(task.title);
    }

    @Override
    public int hashCode() {
        return Objects.hash(title);
    }
}
