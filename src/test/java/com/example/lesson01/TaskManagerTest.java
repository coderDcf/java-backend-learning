package com.example.lesson01;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TaskManagerTest {
    @Test
    void shouldAddAndFindTaskByTitle() {
        TaskManager manager = new TaskManager();
        Task task = new Task("学习 Java");

        manager.addTask(task);

        Task found = manager.findByTitle("学习 Java").orElseThrow();
        assertEquals(task, found);
    }

    @Test
    void shouldReturnEmptyWhenTaskDoesNotExist() {
        TaskManager manager = new TaskManager();

        assertTrue(manager.findByTitle("不存在的任务").isEmpty());
    }

    @Test
    void shouldRejectDuplicateTitle() {
        TaskManager manager = new TaskManager();
        manager.addTask(new Task("学习 Java"));

        assertThrows(
                IllegalArgumentException.class,
                () -> manager.addTask(new Task("学习 Java"))
        );
    }

    @Test
    void shouldFindAllTasksByStatus() {
        TaskManager manager = new TaskManager();
        Task firstTodo = new Task("学习 Java");
        Task secondTodo = new Task("练习单元测试");
        Task inProgress = new Task("完成第六个需求");
        inProgress.start();
        manager.addTask(firstTodo);
        manager.addTask(secondTodo);
        manager.addTask(inProgress);

        List<Task> todoTasks = manager.findByStatus(TaskStatus.TODO);

        assertEquals(List.of(firstTodo, secondTodo), todoTasks);
    }

    @Test
    void shouldReturnEmptyListWhenNoTaskMatchesStatus() {
        TaskManager manager = new TaskManager();
        manager.addTask(new Task("学习 Java"));

        List<Task> doneTasks = manager.findByStatus(TaskStatus.DONE);

        assertNotNull(doneTasks);
        assertTrue(doneTasks.isEmpty());
    }
}
