package com.example.lesson01.agent;

import com.example.lesson01.agent.history.ChatPromptMessage;
import com.example.lesson01.agent.runtime.AgentRuntimeConfig;
import com.example.lesson01.agent.skill.SkillToolRegistry;
import com.example.lesson01.agent.tool.LocalToolRegistry;
import com.example.lesson01.agent.tool.AgentToolRegistry;
import com.example.lesson01.agent.tool.ToolCallEvent;
import com.example.lesson01.agent.tool.ToolRunContext;
import com.example.lesson01.evaluation.EvaluationTraceContext;
import com.example.lesson01.evaluation.EvaluationTraceService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

@Service
@ConditionalOnProperty(name = "app.ai.provider", havingValue = "stub", matchIfMissing = true)
public class StubAssistantService implements AssistantService {
    private final LocalToolRegistry localToolRegistry;
    private final AgentToolRegistry agentToolRegistry;
    private final SkillToolRegistry skillToolRegistry;
    private final ObjectMapper objectMapper;
    private final EvaluationTraceService evaluationTraceService;

    public StubAssistantService(
            LocalToolRegistry localToolRegistry,
            AgentToolRegistry agentToolRegistry,
            SkillToolRegistry skillToolRegistry,
            ObjectMapper objectMapper,
            EvaluationTraceService evaluationTraceService
    ) {
        this.localToolRegistry = localToolRegistry;
        this.agentToolRegistry = agentToolRegistry;
        this.skillToolRegistry = skillToolRegistry;
        this.objectMapper = objectMapper;
        this.evaluationTraceService = evaluationTraceService;
    }

    @Override
    public Flux<AssistantReplyEvent> streamReply(
            AgentRuntimeConfig agent,
            String sessionId,
            String taskId,
            List<ChatPromptMessage> messages,
            EvaluationTraceContext trace
    ) {
        String message = messages.reversed().stream()
                .filter(item -> "USER".equals(item.role()))
                .map(ChatPromptMessage::content)
                .findFirst()
                .orElse("");
        List<Object> availableTools = new ArrayList<>(
                agentToolRegistry.definitions(agent.toolNames(), agent.mcpServerKeys())
        );
        availableTools.addAll(skillToolRegistry.definitions(agent));
        evaluationTraceService.record(trace, "MODEL_REQUEST", "model", "发送本地模型请求", Map.of(
                "provider", "stub",
                "model", "stub",
                "stream", true,
                "messages", messages,
                "skills", agent.skills(),
                "tools", availableTools
        ));
        activateMatchingSkill(agent, sessionId, taskId, message);
        String position = findPosition(message);
        if (position != null && agent.toolNames().contains("get_lol_position_guide")) {
            return traceReply(toolReply(
                    agent.id(),
                    agent.toolNames(),
                    sessionId,
                    taskId,
                    "get_lol_position_guide",
                    Map.of("position", position),
                    result -> "“" + result.path("position").asText() + "”主要活动在"
                            + result.path("activityArea").asText() + "。主要职责包括："
                            + join(result.path("responsibilities")) + "。"
            ), trace);
        }
        String phase = findPhase(message);
        if (phase != null && agent.toolNames().contains("get_lol_match_phase_guide")) {
            return traceReply(toolReply(
                    agent.id(),
                    agent.toolNames(),
                    sessionId,
                    taskId,
                    "get_lol_match_phase_guide",
                    Map.of("phase", phase),
                    result -> result.path("phase").asText() + "的主要目标包括："
                            + join(result.path("primaryObjectives")) + "。"
            ), trace);
        }
        String term = findTerm(message);
        if (term != null && agent.toolNames().contains("explain_lol_term")) {
            return traceReply(toolReply(
                    agent.id(),
                    agent.toolNames(),
                    sessionId,
                    taskId,
                    "explain_lol_term",
                    Map.of("term", term),
                    result -> result.path("term").asText() + "：" + result.path("definition").asText()
                            + "例如：" + result.path("example").asText()
            ), trace);
        }
        if (isGameOverviewQuestion(message) && agent.toolNames().contains("get_league_of_legends_overview")) {
            return traceReply(toolReply(
                    agent.id(),
                    agent.toolNames(),
                    sessionId,
                    taskId,
                    "get_league_of_legends_overview",
                    Map.of(),
                    result -> "英雄联盟是" + result.path("gameType").asText()
                            + "，主要地图是“" + result.path("primaryMap").asText() + "”。获胜条件是"
                            + result.path("winCondition").asText() + "。"
            ), trace);
        }
        return traceReply(Flux.just(
                "本地对话链路已经接通。",
                "你刚才的问题是：“" + message + "”。",
                "当前请求携带了 " + messages.size() + " 条会话消息。"
        ).map(AssistantReplyEvent::delta), trace);
    }

    @Override
    public String provider() {
        return "stub";
    }

    private void activateMatchingSkill(
            AgentRuntimeConfig agent,
            String sessionId,
            String taskId,
            String message
    ) {
        skillToolRegistry.matchingCallback(agent, message).ifPresent(callback -> {
            ToolRunContext runContext = new ToolRunContext(
                    agent.id(),
                    sessionId,
                    taskId,
                    ignored -> {
                    }
            );
            callback.call(
                    writeJson(Map.of("reason", "本地模型匹配到用户意图")),
                    new ToolContext(Map.of(ToolRunContext.CONTEXT_KEY, runContext))
            );
        });
    }

    private Flux<AssistantReplyEvent> toolReply(
            long agentId,
            List<String> allowedToolNames,
            String sessionId,
            String taskId,
            String toolName,
            Map<String, String> arguments,
            Function<JsonNode, String> formatter
    ) {
        return Flux.defer(() -> {
            List<AssistantReplyEvent> events = new ArrayList<>();
            ToolRunContext runContext = new ToolRunContext(
                    agentId,
                    sessionId,
                    taskId,
                    event -> events.add(toAssistantEvent(event))
            );
            ToolCallback callback = localToolRegistry.callbacks(allowedToolNames).stream()
                    .filter(tool -> toolName.equals(tool.getToolDefinition().name()))
                    .findFirst()
                    .orElseThrow();
            String result = callback.call(
                    writeJson(arguments),
                    new ToolContext(Map.of(ToolRunContext.CONTEXT_KEY, runContext))
            );
            events.add(AssistantReplyEvent.delta(formatter.apply(readJson(result))));
            return Flux.fromIterable(events);
        });
    }

    private boolean isGameOverviewQuestion(String message) {
        return message.contains("英雄联盟是什么")
                || message.contains("怎么玩")
                || message.contains("获胜条件")
                || message.contains("基础玩法")
                || message.contains("新手入门");
    }

    private String findPosition(String message) {
        for (String position : List.of("上路", "上单", "打野", "中路", "中单", "下路", "射手", "辅助")) {
            if (message.contains(position)) {
                return position;
            }
        }
        return null;
    }

    private String findPhase(String message) {
        for (String phase : List.of("前期", "中期", "后期")) {
            if (message.contains(phase)) {
                return phase;
            }
        }
        return null;
    }

    private String findTerm(String message) {
        for (String term : List.of("补刀", "对线", "Gank", "gank", "游走", "视野", "控线", "推线", "开团", "拉扯", "Carry", "carry")) {
            if (message.contains(term)) {
                return term;
            }
        }
        return null;
    }

    private String writeJson(Map<String, String> arguments) {
        try {
            return objectMapper.writeValueAsString(arguments);
        }
        catch (Exception error) {
            throw new IllegalStateException("无法生成工具参数", error);
        }
    }

    private JsonNode readJson(String result) {
        try {
            return objectMapper.readTree(result);
        }
        catch (Exception error) {
            throw new IllegalStateException("无法读取英雄联盟工具结果", error);
        }
    }

    private String join(JsonNode values) {
        List<String> items = new ArrayList<>();
        values.forEach(value -> items.add(value.asText()));
        return String.join("、", items);
    }

    private AssistantReplyEvent toAssistantEvent(ToolCallEvent event) {
        return switch (event.type()) {
            case STARTED -> AssistantReplyEvent.toolStarted(event.execution());
            case COMPLETED -> AssistantReplyEvent.toolCompleted(event.execution());
            case FAILED -> AssistantReplyEvent.toolFailed(event.execution());
        };
    }

    private Flux<AssistantReplyEvent> traceReply(
            Flux<AssistantReplyEvent> reply,
            EvaluationTraceContext trace
    ) {
        java.util.concurrent.atomic.AtomicInteger chunkIndex = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicInteger characterCount = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicBoolean responseStarted = new java.util.concurrent.atomic.AtomicBoolean();
        return Flux.concat(
                Flux.just(AssistantReplyEvent.reasoningDelta("正在分析问题，并选择合适的信息来源。")),
                reply
        ).doOnNext(event -> {
            if (!"message.delta".equals(event.type())) {
                return;
            }
            int index = chunkIndex.incrementAndGet();
            characterCount.addAndGet(event.content().length());
            if (responseStarted.compareAndSet(false, true)) {
                evaluationTraceService.record(
                        trace,
                        "MODEL_RESPONSE_STARTED",
                        "model",
                        "本地模型开始返回响应",
                        Map.of("firstChunkIndex", index)
                );
            }
        }).doOnComplete(() -> evaluationTraceService.record(
                trace,
                "MODEL_RESPONSE_COMPLETED",
                "model",
                "本地模型响应接收完成",
                Map.of(
                        "chunkCount", chunkIndex.get(),
                        "responseCharacters", characterCount.get()
                )
        ));
    }
}
