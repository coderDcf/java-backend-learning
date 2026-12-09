package com.example.lesson01;

import java.util.Objects;

public class Task {
    private final String title;
    private final String description;
    private TaskStatus status;
    private final TaskPriority priority;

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
    }

    public boolean isCompleted() {
        return status == TaskStatus.DONE;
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
        return "Task{title='%s', description='%s', status=%s}"
                .formatted(title, description, status);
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
