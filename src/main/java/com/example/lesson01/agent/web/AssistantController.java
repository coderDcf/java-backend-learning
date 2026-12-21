package com.example.lesson01.agent.web;

import com.example.lesson01.agent.AgentProperties;
import com.example.lesson01.agent.AssistantReplyEvent;
import com.example.lesson01.agent.AssistantService;
import com.example.lesson01.agent.ReasoningTraceDetails;
import com.example.lesson01.agent.TokenUsageDetails;
import com.example.lesson01.agent.ThinkingStepCollector;
import com.example.lesson01.agent.history.ChatHistoryService;
import com.example.lesson01.agent.history.ConversationSummary;
import com.example.lesson01.agent.history.StoredChatMessage;
import com.example.lesson01.agent.model.ModelSelectionService;
import com.example.lesson01.agent.prompt.SystemPromptService;
import com.example.lesson01.agent.prompt.SystemPromptSettings;
import com.example.lesson01.agent.tool.LocalToolRegistry;
import com.example.lesson01.agent.tool.ToolDefinitionDetails;
import com.example.lesson01.agent.tool.ToolExecutionDetails;
import com.example.lesson01.knowledge.KnowledgeSearchResult;
import com.example.lesson01.knowledge.KnowledgeService;
import com.example.lesson01.evaluation.EvaluationTraceContext;
import com.example.lesson01.evaluation.EvaluationTraceService;
import com.example.lesson01.web.ApiResponse;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.scheduler.Schedulers;
import reactor.core.publisher.SignalType;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

@RestController
@RequestMapping("/api/assistant")
public class AssistantController {
    private static final Logger LOGGER = LoggerFactory.getLogger(AssistantController.class);

    private final AssistantService assistantService;
    private final AgentProperties properties;
    private final ModelSelectionService modelSelectionService;
    private final SystemPromptService systemPromptService;
    private final ChatHistoryService chatHistoryService;
    private final LocalToolRegistry localToolRegistry;
    private final KnowledgeService knowledgeService;
    private final EvaluationTraceService evaluationTraceService;

    public AssistantController(
            AssistantService assistantService,
            AgentProperties properties,
            ModelSelectionService modelSelectionService,
            SystemPromptService systemPromptService,
            ChatHistoryService chatHistoryService,
            LocalToolRegistry localToolRegistry,
            KnowledgeService knowledgeService,
            EvaluationTraceService evaluationTraceService
    ) {
        this.assistantService = assistantService;
        this.properties = properties;
        this.modelSelectionService = modelSelectionService;
        this.systemPromptService = systemPromptService;
        this.chatHistoryService = chatHistoryService;
        this.localToolRegistry = localToolRegistry;
        this.knowledgeService = knowledgeService;
        this.evaluationTraceService = evaluationTraceService;
    }

    @GetMapping("/status")
    public ApiResponse<AssistantStatusResponse> status() {
        boolean configured = "stub".equals(assistantService.provider()) || properties.isQwenConfigured();
        AssistantStatusResponse status = new AssistantStatusResponse(
                assistantService.provider(),
                modelSelectionService.currentModel(),
                configured
        );
        return ApiResponse.success(HttpStatus.OK, "查询成功", status);
    }

    @GetMapping("/models")
    public ApiResponse<ModelCatalogResponse> models(
            @RequestParam(defaultValue = "false") boolean refresh
    ) {
        ModelCatalogResponse response = new ModelCatalogResponse(
                modelSelectionService.currentModel(),
                modelSelectionService.availableModels(refresh)
        );
        return ApiResponse.success(HttpStatus.OK, "查询成功", response);
    }

    @PutMapping("/model")
    public ApiResponse<AssistantStatusResponse> selectModel(
            @Valid @RequestBody SelectModelRequest request
    ) {
        String selectedModel = modelSelectionService.selectModel(request.model());
        AssistantStatusResponse response = new AssistantStatusResponse(
                assistantService.provider(),
                selectedModel,
                "stub".equals(assistantService.provider()) || properties.isQwenConfigured()
        );
        return ApiResponse.success(HttpStatus.OK, "模型已切换", response);
    }

    @GetMapping("/system-prompt")
    public ApiResponse<SystemPromptSettings> systemPrompt() {
        return ApiResponse.success(HttpStatus.OK, "查询成功", systemPromptService.getSettings());
    }

    @PutMapping("/system-prompt")
    public ApiResponse<SystemPromptSettings> updateSystemPrompt(
            @Valid @RequestBody UpdateSystemPromptRequest request
    ) {
        SystemPromptSettings settings = systemPromptService.updatePrompt(request.systemPrompt());
        return ApiResponse.success(HttpStatus.OK, "系统提示词已保存", settings);
    }

    @GetMapping("/sessions")
    public ApiResponse<List<ConversationSummary>> sessions() {
        return ApiResponse.success(HttpStatus.OK, "查询成功", chatHistoryService.listConversations());
    }

    @GetMapping("/tools")
    public ApiResponse<List<ToolDefinitionDetails>> tools() {
        return ApiResponse.success(HttpStatus.OK, "查询成功", localToolRegistry.definitions());
    }

    @GetMapping("/sessions/{sessionId}/messages")
    public ApiResponse<List<StoredChatMessage>> messages(@PathVariable String sessionId) {
        return ApiResponse.success(HttpStatus.OK, "查询成功", chatHistoryService.getMessages(sessionId));
    }

    @DeleteMapping("/sessions/{sessionId}")
    public ApiResponse<Void> deleteConversation(@PathVariable String sessionId) {
        boolean deleted = chatHistoryService.deleteConversation(sessionId);
        return ApiResponse.success(
                HttpStatus.OK,
                deleted ? "会话已删除" : "会话不存在或已删除"
        );
    }

    @PostMapping(
            value = "/messages",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.TEXT_EVENT_STREAM_VALUE + ";charset=UTF-8"
    )
    public Flux<ServerSentEvent<ChatStreamEvent>> sendMessage(
            @Valid @RequestBody AssistantMessageRequest request,
            HttpServletResponse response
    ) {
        long startedAtNanos = System.nanoTime();
        String modelName = modelSelectionService.currentModel();
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        chatHistoryService.startTurn(request.sessionId(), request.taskId(), request.message());
        EvaluationTraceContext evaluationTrace = evaluationTraceService.start(
                request.sessionId(),
                request.taskId(),
                assistantService.provider(),
                modelName,
                request.message()
        );
        StringBuilder assistantContent = new StringBuilder();
        StringBuilder reasoningContent = new StringBuilder();
        ThinkingStepCollector thinkingSteps = new ThinkingStepCollector();
        AtomicReference<TokenUsageDetails> tokenUsage = new AtomicReference<>();
        List<KnowledgeSearchResult> citations = new CopyOnWriteArrayList<>();
        Map<String, ToolExecutionDetails> toolExecutions = new ConcurrentHashMap<>();

        Flux<ServerSentEvent<ChatStreamEvent>> deltas = assistantService
                .streamReply(
                        request.sessionId(),
                        request.taskId(),
                        chatHistoryService.getPromptMessages(request.sessionId()),
                        evaluationTrace
                )
                .doOnNext(replyEvent -> {
                    if ("message.delta".equals(replyEvent.type())) {
                        assistantContent.append(replyEvent.content());
                    }
                    if ("message.reasoning.delta".equals(replyEvent.type())) {
                        reasoningContent.append(replyEvent.content());
                    }
                    if ("message.usage".equals(replyEvent.type())) {
                        tokenUsage.set(replyEvent.usage());
                    }
                    if ("citation".equals(replyEvent.type()) && replyEvent.citation() != null) {
                        citations.add(replyEvent.citation());
                    }
                    if (replyEvent.tool() != null) {
                        toolExecutions.put(replyEvent.tool().id(), replyEvent.tool());
                    }
                    thinkingSteps.accept(replyEvent);
                    traceReplyEvent(evaluationTrace, replyEvent);
                })
                .map(replyEvent -> event(
                        replyEvent.type(),
                        toStreamEvent(replyEvent, request.sessionId(), request.taskId())
                ));

        Flux<ServerSentEvent<ChatStreamEvent>> completed = Flux.defer(() -> {
                    ReasoningTraceDetails reasoning = reasoningTrace(
                            modelName,
                            startedAtNanos,
                            citations.size(),
                            toolExecutions.size(),
                            reasoningContent.toString(),
                            thinkingSteps.steps()
                    );
                    long messageId = chatHistoryService.saveAssistantMessage(
                            request.sessionId(),
                            request.taskId(),
                            assistantContent.toString(),
                            tokenUsage.get(),
                            reasoning
                    );
                    knowledgeService.saveCitations(messageId, citations);
                    evaluationTraceService.complete(
                            evaluationTrace,
                            assistantContent.toString(),
                            tokenUsage.get()
                    );
                    return Flux.just(
                            event(
                                    "message.reasoning",
                                    ChatStreamEvent.reasoning(
                                            reasoning,
                                            request.sessionId(),
                                            request.taskId()
                                    )
                            ),
                            event(
                                    "message.completed",
                                    ChatStreamEvent.completed(request.sessionId(), request.taskId())
                            )
                    );
                })
                .subscribeOn(Schedulers.boundedElastic());

        return deltas.concatWith(completed)
                .onErrorResume(error -> {
                    LOGGER.warn("对话处理失败: {}: {}", error.getClass().getSimpleName(), error.getMessage());
                    persistEvaluationFailure(evaluationTrace, error);
                    return Flux.just(event(
                            "error",
                            ChatStreamEvent.error(
                                    readableMessage(error),
                                    request.sessionId(),
                                    request.taskId()
                            )
                    ));
                })
                .doFinally(signalType -> {
                    if (signalType == SignalType.CANCEL) {
                        persistEvaluationFailure(
                                evaluationTrace,
                                new IllegalStateException("客户端在回答完成前取消了请求")
                        );
                    }
                });
    }

    private ServerSentEvent<ChatStreamEvent> event(String name, ChatStreamEvent data) {
        return ServerSentEvent.<ChatStreamEvent>builder()
                .event(name)
                .data(data)
                .build();
    }

    private ChatStreamEvent toStreamEvent(
            AssistantReplyEvent event,
            String sessionId,
            String taskId
    ) {
        if ("message.delta".equals(event.type())) {
            return ChatStreamEvent.delta(event.content(), sessionId, taskId);
        }
        if ("message.reasoning.delta".equals(event.type())) {
            return ChatStreamEvent.reasoningDelta(event.content(), sessionId, taskId);
        }
        if ("message.usage".equals(event.type())) {
            return ChatStreamEvent.usage(event.usage(), sessionId, taskId);
        }
        if ("citation".equals(event.type())) {
            return ChatStreamEvent.citation(event.citation(), sessionId, taskId);
        }
        if (event.knowledge() != null) {
            return ChatStreamEvent.knowledge(event.type(), event.knowledge(), sessionId, taskId);
        }
        return ChatStreamEvent.tool(
                event.type(),
                event.tool(),
                sessionId,
                taskId
        );
    }

    private String readableMessage(Throwable error) {
        if (error instanceof IllegalStateException && error.getMessage() != null) {
            return error.getMessage();
        }

        String message = error.getMessage() == null ? "" : error.getMessage();
        if (message.contains("model_not_found") || message.contains("Model not exist")) {
            return "当前模型不可用，请检查 QWEN_MODEL 配置";
        }
        if (message.contains("401") || message.contains("unauthorized")) {
            return "模型鉴权失败，请检查 API Key 与 Base URL 是否匹配";
        }
        if (message.contains("429") || message.contains("rate_limit")) {
            return "模型请求过于频繁或额度不足，请稍后重试";
        }
        return "模型服务暂时不可用，请稍后重试";
    }

    private void traceReplyEvent(
            EvaluationTraceContext trace,
            AssistantReplyEvent replyEvent
    ) {
        if (replyEvent.tool() != null) {
            String type = switch (replyEvent.type()) {
                case "tool.started" -> "TOOL_STARTED";
                case "tool.completed" -> "TOOL_COMPLETED";
                case "tool.failed" -> "TOOL_FAILED";
                default -> "TOOL_EVENT";
            };
            String title = switch (type) {
                case "TOOL_STARTED" -> "模型请求调用工具 " + replyEvent.tool().name();
                case "TOOL_COMPLETED" -> "工具返回结果 " + replyEvent.tool().name();
                case "TOOL_FAILED" -> "工具调用失败 " + replyEvent.tool().name();
                default -> "工具事件 " + replyEvent.tool().name();
            };
            evaluationTraceService.record(
                    trace,
                    type,
                    "tool",
                    title,
                    replyEvent.tool(),
                    replyEvent.tool().durationMs()
            );
        }
        if ("message.usage".equals(replyEvent.type()) && replyEvent.usage() != null) {
            evaluationTraceService.record(
                    trace,
                    "TOKEN_USAGE",
                    "model",
                    "模型返回 Token 用量",
                    replyEvent.usage()
            );
        }
    }

    private void persistEvaluationFailure(EvaluationTraceContext trace, Throwable error) {
        try {
            evaluationTraceService.fail(trace, error);
        }
        catch (RuntimeException traceError) {
            LOGGER.warn("评测追踪保存失败: {}", traceError.getMessage());
        }
    }

    private ReasoningTraceDetails reasoningTrace(
            String modelName,
            long startedAtNanos,
            int citationCount,
            int toolCount,
            String reasoningContent,
            List<com.example.lesson01.agent.ThinkingStepDetails> thinkingSteps
    ) {
        String summary;
        if (citationCount > 0 && toolCount > 0) {
            summary = "先检索知识库并调用工具核对信息，再结合当前会话组织回答。";
        }
        else if (citationCount > 0) {
            summary = "先检索知识库相关片段，再结合当前会话组织回答。";
        }
        else if (toolCount > 0) {
            summary = "先调用工具获取结构化信息，再结合当前会话组织回答。";
        }
        else {
            summary = "基于当前问题和会话上下文直接组织回答。";
        }
        long durationMs = Math.max(0, (System.nanoTime() - startedAtNanos) / 1_000_000);
        return new ReasoningTraceDetails(
                summary,
                reasoningContent.isBlank() ? null : reasoningContent,
                modelName,
                durationMs,
                citationCount,
                toolCount,
                thinkingSteps
        );
    }
}
