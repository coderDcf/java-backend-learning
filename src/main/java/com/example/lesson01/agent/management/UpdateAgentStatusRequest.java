package com.example.lesson01.agent.management;

import jakarta.validation.constraints.NotNull;

public record UpdateAgentStatusRequest(
        @NotNull(message = "Agent 状态不能为空") Boolean active
) {
}
