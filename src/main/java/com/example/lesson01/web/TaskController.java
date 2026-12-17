package com.example.lesson01.web;

import com.example.lesson01.domain.Task;
import com.example.lesson01.service.TaskManager;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tasks")
public class TaskController {
    private final TaskManager taskManager;

    public TaskController(TaskManager taskManager) {
        this.taskManager = taskManager;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<TaskResponse> createTask(@Valid @RequestBody CreateTaskRequest request) {
        String description = request.description() == null ? "" : request.description();
        Task task = new Task(request.title(), description);
        taskManager.addTask(task);
        return ApiResponse.success(HttpStatus.CREATED, "创建成功", TaskResponse.from(task));
    }

    @DeleteMapping
    public ApiResponse<Void> deleteTask(@RequestParam long id) {
        taskManager.deleteById(id);
        return ApiResponse.success(HttpStatus.OK, "删除成功");
    }
}
