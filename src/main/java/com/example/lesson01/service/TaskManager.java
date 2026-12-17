package com.example.lesson01.service;

import com.example.lesson01.domain.Task;
import com.example.lesson01.domain.TaskStatistics;
import com.example.lesson01.domain.TaskStatus;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public class TaskManager {
    private final List<Task> tasks = new ArrayList<>();
    private long nextId = 1;

    public synchronized void addTask(Task task) {
        Objects.requireNonNull(task, "任务不能为空");

        if (findByTitle(task.getTitle()).isPresent()) {
            throw new IllegalArgumentException("任务标题不能重复");
        }

        task.assignId(nextId++);
        tasks.add(task);
    }

    public synchronized void addTasks(List<Task> newTasks) {
        Objects.requireNonNull(newTasks, "任务列表不能为空");

        Set<String> titles = new HashSet<>();
        tasks.forEach(task -> titles.add(task.getTitle()));

        for (Task task : newTasks) {
            Objects.requireNonNull(task, "任务不能为空");
            if (!titles.add(task.getTitle())) {
                throw new IllegalArgumentException("任务标题不能重复");
            }
        }

        for (Task task : newTasks) {
            task.assignId(nextId++);
            tasks.add(task);
        }
    }

    public synchronized Optional<Task> findByTitle(String title) {
        if (title == null || title.isBlank()) {
            return Optional.empty();
        }

        return tasks.stream()
                .filter(task -> task.getTitle().equals(title))
                .findFirst();
    }

    public synchronized List<Task> findAll() {
        return List.copyOf(tasks);
    }

    public synchronized Task updateTask(long id, String title, String description) {
        Task task = findById(id);

        boolean duplicateTitle = tasks.stream()
                .anyMatch(existingTask -> existingTask != task
                        && existingTask.getTitle().equals(title));
        if (duplicateTitle) {
            throw new IllegalArgumentException("任务标题不能重复");
        }

        task.updateDetails(title, description);
        return task;
    }

    public synchronized Task updateTaskStatus(long id, TaskStatus status) {
        Objects.requireNonNull(status, "任务状态不能为空");
        Task task = findById(id);

        if (task.getStatus() == status) {
            return task;
        }

        switch (status) {
            case TODO -> task.reopen();
            case IN_PROGRESS -> task.start();
            case DONE -> task.complete();
            case CANCELLED -> task.cancel();
        }
        return task;
    }

    public synchronized void deleteById(long id) {
        boolean removed = tasks.removeIf(task -> task.getId() == id);
        if (!removed) {
            throw new TaskNotFoundException(id);
        }
    }

    public synchronized List<Task> findByStatus(TaskStatus status) {
        if (status == null) {
            return List.of();
        }

        return tasks.stream()
                .filter(task -> task.getStatus() == status)
                .toList();
    }

    public synchronized TaskStatistics getStatistics() {
        int todo = 0;
        int inProgress = 0;
        int done = 0;

        for (Task task : tasks) {
            switch (task.getStatus()) {
                case TODO -> todo++;
                case IN_PROGRESS -> inProgress++;
                case DONE -> done++;
                case CANCELLED -> {
                }
            }
        }

        return new TaskStatistics(tasks.size(), todo, inProgress, done);
    }

    private Task findById(long id) {
        return tasks.stream()
                .filter(task -> task.getId() == id)
                .findFirst()
                .orElseThrow(() -> new TaskNotFoundException(id));
    }
}
