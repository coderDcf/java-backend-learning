package com.example.lesson01;

import org.junit.jupiter.api.Test;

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
}
