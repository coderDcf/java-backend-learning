package com.example.lesson01.service;

import com.example.lesson01.domain.Task;
import com.example.lesson01.domain.TaskStatistics;
import com.example.lesson01.domain.TaskStatus;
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
        assertEquals(1L, found.getId());
    }

    @Test
    void shouldAssignIncrementingIdsWhenAddingTasks() {
        TaskManager manager = new TaskManager();
        Task firstTask = new Task("学习 Java");
        Task secondTask = new Task("练习单元测试");

        manager.addTask(firstTask);
        manager.addTask(secondTask);

        assertEquals(1L, firstTask.getId());
        assertEquals(2L, secondTask.getId());
    }

    @Test
    void shouldReturnEmptyWhenTaskDoesNotExist() {
        TaskManager manager = new TaskManager();

        assertTrue(manager.findByTitle("不存在的任务").isEmpty());
    }

    @Test
    void shouldFindAllTasks() {
        TaskManager manager = new TaskManager();
        Task firstTask = new Task("学习 Java");
        Task secondTask = new Task("练习单元测试");
        manager.addTasks(List.of(firstTask, secondTask));

        assertEquals(List.of(firstTask, secondTask), manager.findAll());
    }

    @Test
    void shouldReturnEmptyListWhenNoTasksExist() {
        TaskManager manager = new TaskManager();

        assertEquals(List.of(), manager.findAll());
    }

    @Test
    void shouldUpdateTaskById() {
        TaskManager manager = new TaskManager();
        Task task = new Task("学习 Java", "学习基础语法");
        manager.addTask(task);

        Task updated = manager.updateTask(task.getId(), "学习 Spring Boot", "编写 REST 接口");

        assertEquals(task, updated);
        assertEquals("学习 Spring Boot", updated.getTitle());
        assertEquals("编写 REST 接口", updated.getDescription());
    }

    @Test
    void shouldRejectDuplicateTitleWhenUpdating() {
        TaskManager manager = new TaskManager();
        Task firstTask = new Task("学习 Java");
        Task secondTask = new Task("练习单元测试");
        manager.addTasks(List.of(firstTask, secondTask));

        assertThrows(
                IllegalArgumentException.class,
                () -> manager.updateTask(secondTask.getId(), "学习 Java", "重复标题")
        );
        assertEquals("练习单元测试", secondTask.getTitle());
    }

    @Test
    void shouldRejectUpdatingMissingTask() {
        TaskManager manager = new TaskManager();

        assertThrows(
                TaskNotFoundException.class,
                () -> manager.updateTask(99, "学习 Java", "任务不存在")
        );
    }

    @Test
    void shouldUpdateTaskStatusById() {
        TaskManager manager = new TaskManager();
        Task task = new Task("推进状态流转");
        manager.addTask(task);

        Task inProgress = manager.updateTaskStatus(task.getId(), TaskStatus.IN_PROGRESS);
        Task done = manager.updateTaskStatus(task.getId(), TaskStatus.DONE);

        assertEquals(task, inProgress);
        assertEquals(TaskStatus.DONE, done.getStatus());
        assertNotNull(done.getCompletedAt());
    }

    @Test
    void shouldRejectInvalidTaskStatusTransition() {
        TaskManager manager = new TaskManager();
        Task task = new Task("不能跨越状态");
        manager.addTask(task);

        assertThrows(
                IllegalStateException.class,
                () -> manager.updateTaskStatus(task.getId(), TaskStatus.DONE)
        );
        assertEquals(TaskStatus.TODO, task.getStatus());
    }

    @Test
    void shouldRejectUpdatingStatusForMissingTask() {
        TaskManager manager = new TaskManager();

        assertThrows(
                TaskNotFoundException.class,
                () -> manager.updateTaskStatus(99, TaskStatus.IN_PROGRESS)
        );
    }

    @Test
    void shouldDeleteTaskById() {
        TaskManager manager = new TaskManager();
        Task task = new Task("学习 Java");
        manager.addTask(task);

        manager.deleteById(task.getId());

        assertTrue(manager.findByTitle("学习 Java").isEmpty());
    }

    @Test
    void shouldRejectDeletingMissingTask() {
        TaskManager manager = new TaskManager();

        TaskNotFoundException exception = assertThrows(
                TaskNotFoundException.class,
                () -> manager.deleteById(99)
        );
        assertEquals("ID 为 99 的任务不存在", exception.getMessage());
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
    void shouldAddMultipleTasks() {
        TaskManager manager = new TaskManager();
        Task firstTask = new Task("学习 Java");
        Task secondTask = new Task("练习单元测试");

        manager.addTasks(List.of(firstTask, secondTask));

        assertEquals(firstTask, manager.findByTitle("学习 Java").orElseThrow());
        assertEquals(secondTask, manager.findByTitle("练习单元测试").orElseThrow());
        assertEquals(1L, firstTask.getId());
        assertEquals(2L, secondTask.getId());
    }

    @Test
    void shouldRejectBatchWhenTitleAlreadyExists() {
        TaskManager manager = new TaskManager();
        manager.addTask(new Task("学习 Java"));

        assertThrows(
                IllegalArgumentException.class,
                () -> manager.addTasks(List.of(
                        new Task("练习单元测试"),
                        new Task("学习 Java")
                ))
        );
        assertTrue(manager.findByTitle("练习单元测试").isEmpty());
    }

    @Test
    void shouldRejectDuplicateTitlesWithinBatch() {
        TaskManager manager = new TaskManager();

        assertThrows(
                IllegalArgumentException.class,
                () -> manager.addTasks(List.of(
                        new Task("学习 Java"),
                        new Task("学习 Java")
                ))
        );
        assertTrue(manager.findByTitle("学习 Java").isEmpty());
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

    @Test
    void shouldCalculateTaskStatistics() {
        TaskManager manager = new TaskManager();
        Task todo = new Task("待办任务");
        Task inProgress = new Task("进行中的任务");
        Task done = new Task("已完成任务");
        Task cancelled = new Task("已取消任务");
        inProgress.start();
        done.start();
        done.complete();
        cancelled.cancel();
        manager.addTasks(List.of(todo, inProgress, done, cancelled));

        TaskStatistics statistics = manager.getStatistics();

        assertEquals(4, statistics.total());
        assertEquals(1, statistics.todo());
        assertEquals(1, statistics.inProgress());
        assertEquals(1, statistics.done());
    }

    @Test
    void shouldReturnZeroStatisticsWhenNoTasksExist() {
        TaskManager manager = new TaskManager();

        assertEquals(new TaskStatistics(0, 0, 0, 0), manager.getStatistics());
    }
}
