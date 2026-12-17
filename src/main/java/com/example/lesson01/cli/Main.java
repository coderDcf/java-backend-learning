package com.example.lesson01.cli;

import com.example.lesson01.domain.Task;
import com.example.lesson01.domain.TaskStatistics;
import com.example.lesson01.service.TaskManager;

public class Main {
    public static void main(String[] args) {
        Task task = new Task("学习 Java 基础", "掌握类、对象和方法的基本用法");
        TaskManager manager = new TaskManager();
        manager.addTask(task);

        System.out.println("创建任务：" + task);
        System.out.println("任务描述：" + task.getDescription());
        task.start();
        System.out.println("开始任务：" + task);
        task.complete();
        System.out.println("完成任务：" + task);
        System.out.println("是否完成：" + task.isCompleted());
        TaskStatistics statistics = manager.getStatistics();
        System.out.printf(
                "任务统计：总数=%d，待办=%d，进行中=%d，已完成=%d%n",
                statistics.total(),
                statistics.todo(),
                statistics.inProgress(),
                statistics.done()
        );
    }
}
