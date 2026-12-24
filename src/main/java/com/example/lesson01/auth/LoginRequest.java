package com.example.lesson01.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank(message = "请输入用户名")
        @Size(max = 80, message = "用户名不能超过 80 个字符")
        String username,
        @NotBlank(message = "请输入密码")
        @Size(max = 200, message = "密码不能超过 200 个字符")
        String password
) {
}
