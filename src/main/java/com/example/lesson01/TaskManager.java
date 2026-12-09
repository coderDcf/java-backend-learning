package com.example.lesson01;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class TaskManager {
    private final List<Task> tasks = new ArrayList<>();

    public void addTask(Task task) {
        Objects.requireNonNull(task, "任务不能为空");

        if (findByTitle(task.getTitle()).isPresent()) {
            throw new IllegalArgumentException("任务标题不能重复");
        }

        tasks.add(task);
    }

    public Optional<Task> findByTitle(String title) {
        if (title == null || title.isBlank()) {
            return Optional.empty();
        }

        return tasks.stream()
                .filter(task -> task.getTitle().equals(title))
                .findFirst();
    }

    public List<Task> findByStatus(TaskStatus status) {
        if (status == null) {
            return List.of();
        }

        return tasks.stream()
                .filter(task -> task.getStatus() == status)
                .toList();
    }
}
