package com.example.lesson01.agent.history;

import com.example.lesson01.agent.tool.ToolExecutionDetails;

record StoredToolExecution(
        ToolExecutionDetails details,
        String taskId
) {
}
