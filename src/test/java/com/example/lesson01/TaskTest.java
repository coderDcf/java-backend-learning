package com.example.lesson01;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TaskTest {
    @Test
    void shouldStoreDescriptionAndStartAsTodo() {
        Task task = new Task("学习 Java 基础", "掌握类、对象和方法的基本用法");

        assertEquals("掌握类、对象和方法的基本用法", task.getDescription());
        assertEquals(TaskStatus.TODO, task.getStatus());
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
}
