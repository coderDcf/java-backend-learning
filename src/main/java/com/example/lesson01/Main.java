package com.example.lesson01;

public class Main {
    public static void main(String[] args) {
        Task task = new Task("学习 Java 基础", "掌握类、对象和方法的基本用法");

        System.out.println("创建任务：" + task);
        System.out.println("任务描述：" + task.getDescription());
        task.start();
        System.out.println("开始任务：" + task);
        task.complete();
        System.out.println("完成任务：" + task);
        System.out.println("是否完成：" + task.isCompleted());
    }
}
