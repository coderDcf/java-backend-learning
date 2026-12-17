package com.example.lesson01.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class TaskTest {
    @Test
    void shouldStoreDescriptionAndStartAsTodo() {
        Task task = new Task("学习 Java 基础", "掌握类、对象和方法的基本用法");

        assertEquals("掌握类、对象和方法的基本用法", task.getDescription());
        assertEquals(TaskStatus.TODO, task.getStatus());
    }

    @Test
    void shouldTitle() {
        Task task = new Task("学习 Java 基础", "掌握类、对象和方法的基本用法");

        assertEquals("学习 Java 基础", task.getTitle());
    }

    @Test
    void shouldUpdateTitleAndDescription() {
        Task task = new Task("学习 Java", "学习基础语法");

        task.updateDetails("学习 Spring Boot", "编写 REST 接口");

        assertEquals("学习 Spring Boot", task.getTitle());
        assertEquals("编写 REST 接口", task.getDescription());
    }

    @Test
    void shouldRejectBlankTitleWhenUpdating() {
        Task task = new Task("学习 Java");

        assertThrows(IllegalArgumentException.class, () -> task.updateDetails(" ", "无效更新"));
    }

    @Test
    void shouldMoveFromTodoToDone() {
        Task task = new Task("学习 Java 基础");

        task.start();
        task.complete();

        assertEquals(TaskStatus.DONE, task.getStatus());
        assertTrue(task.isCompleted());
    }

    @Test
    void shouldRejectBlankTitle() {
        assertThrows(IllegalArgumentException.class, () -> new Task("  "));
    }

    @Test
    void shouldNotCompleteTodoTaskDirectly() {
        Task task = new Task("学习 Java 基础");

        assertThrows(IllegalStateException.class, task::complete);
    }

    @Test
    void shouldHaveMediumPriorityByDefault() {
        Task task = new Task("学习 Java 基础");

        assertEquals(TaskPriority.MEDIUM, task.getPriority());
    }

    @Test
    void shouldCancelTodoTask() {
        Task task = new Task("学习 Java");

        task.cancel();

        assertEquals(TaskStatus.CANCELLED, task.getStatus());
    }

    @Test
    void shouldCancelInProgressTask() {
        Task task = new Task("学习 Java");
        task.start();

        task.cancel();

        assertEquals(TaskStatus.CANCELLED, task.getStatus());
    }

    @Test
    void shouldNotCancelCompletedTask() {
        Task task = new Task("学习 Java");
        task.start();
        task.complete();

        assertThrows(IllegalStateException.class, task::cancel);
        assertEquals(TaskStatus.DONE, task.getStatus());
    }

    @Test
    void shouldReopenTask() {
        Task task = new Task("学习 Java");
        task.start();
        task.complete();
        task.reopen();

        assertEquals(TaskStatus.TODO, task.getStatus());
    }

    @Test
    void shouldNotReopenTodoTask() {
        Task task = new Task("学习 Java");

        assertThrows(IllegalStateException.class, task::reopen);
        assertEquals(TaskStatus.TODO, task.getStatus());
    }

    @Test
    void testCreatedAt() {
        Instant before = Instant.now();
        Task task = new Task("学习 Java");
        Instant after = Instant.now();

        assertFalse(task.getCreatedAt().isBefore(before));
        assertFalse(task.getCreatedAt().isAfter(after));
    }

    @Test
    void shouldRecordCompletionTime() {
        Task task = new Task("学习 Java");
        assertNull(task.getCompletedAt());

        task.start();
        task.complete();

        assertNotNull(task.getCompletedAt());
    }

    @Test
    void shouldClearCompletionTimeWhenReopened() {
        Task task = new Task("学习 Java");
        task.start();
        task.complete();
        task.reopen();

        assertNull(task.getCompletedAt());
    }
}
