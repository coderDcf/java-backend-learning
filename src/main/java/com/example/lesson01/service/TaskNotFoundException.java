package com.example.lesson01.service;

public class TaskNotFoundException extends RuntimeException {
    public TaskNotFoundException(long id) {
        super("ID 为 " + id + " 的任务不存在");
    }
}
