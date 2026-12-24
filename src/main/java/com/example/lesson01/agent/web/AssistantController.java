package com.example.lesson01.agent.web;

import com.example.lesson01.agent.AgentProperties;
import com.example.lesson01.agent.AssistantReplyEvent;
import com.example.lesson01.agent.AssistantService;
import com.example.lesson01.agent.ReasoningTraceDetails;
import com.example.lesson01.agent.TokenUsageDetails;
import com.example.lesson01.agent.ThinkingStepCollector;
import com.example.lesson01.agent.history.ChatHistoryService;
import com.example.lesson01.agent.history.ChatPromptMessage;
import com.example.lesson01.agent.history.ConversationPage;
import com.example.lesson01.agent.history.StoredChatMessage;
import com.example.lesson01.agent.runtime.ActiveGenerationRegistry;
import com.example.lesson01.agent.runtime.AgentRuntimeConfig;
import com.example.lesson01.agent.runtime.AgentRuntimeService;
import com.example.lesson01.agent.skill.SkillInvocationService;
import com.example.lesson01.agent.tool.AgentToolRegistry;
import com.example.lesson01.agent.tool.ToolDefinitionDetails;
import com.example.lesson01.agent.tool.ToolExecutionDetails;
import com.example.lesson01.knowledge.KnowledgeSearchResult;
import com.example.lesson01.knowledge.KnowledgeService;
import com.example.lesson01.evaluation.EvaluationTraceContext;
import com.example.lesson01.evaluation.EvaluationTraceService;
import com.example.lesson01.web.ApiResponse;
import com.example.lesson01.auth.CurrentUserService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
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
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

@RestController
@RequestMapping("/api/agents")
public class AssistantController {
    private static final Logger LOGGER = LoggerFactory.getLogger(AssistantController.class);

    private final AssistantService assistantService;
    private final AgentProperties properties;
    private final AgentRuntimeService agentRuntimeService;
    private final ChatHistoryService chatHistoryService;
    private final AgentToolRegistry agentToolRegistry;
    private final KnowledgeService knowledgeService;
    private final EvaluationTraceService evaluationTraceService;
    private final ActiveGenerationRegistry activeGenerationRegistry;
    private final SkillInvocationService skillInvocationService;
    private final CurrentUserService currentUserService;

    public AssistantController(
            AssistantService assistantService,
            AgentProperties properties,
            AgentRuntimeService agentRuntimeService,
            ChatHistoryService chatHistoryService,
            AgentToolRegistry agentToolRegistry,
            KnowledgeService knowledgeService,
            EvaluationTraceService evaluationTraceService,
            ActiveGenerationRegistry activeGenerationRegistry,
            SkillInvocationService skillInvocationService,
            CurrentUserService currentUserService
    ) {
        this.assistantService = assistantService;
        this.properties = properties;
        this.agentRuntimeService = agentRuntimeService;
        this.chatHistoryService = chatHistoryService;
        this.agentToolRegistry = agentToolRegistry;
        this.knowledgeService = knowledgeService;
        this.evaluationTraceService = evaluationTraceService;
        this.activeGenerationRegistry = activeGenerationRegistry;
        this.skillInvocationService = skillInvocationService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/status")
    public ApiResponse<AssistantStatusResponse> status(@RequestParam long agentId) {
        AgentRuntimeConfig agent = agentRuntimeService.get(agentId);
        boolean configured = "stub".equals(assistantService.provider()) || properties.isQwenConfigured();
        AssistantStatusResponse status = new AssistantStatusResponse(
                assistantService.provider(),
                agent.modelName(),
                configured
        );
        return ApiResponse.success(HttpStatus.OK, "查询成功", status);
    }

    @GetMapping("/sessions")
    public ApiResponse<ConversationPage> sessions(
            @RequestParam long agentId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize
    ) {
        agentRuntimeService.get(agentId);
        return ApiResponse.success(
                HttpStatus.OK,
                "查询成功",
                chatHistoryService.listConversations(currentUserService.requireUserId(), agentId, page, pageSize)
        );
    }

    @GetMapping("/tools")
    public ApiResponse<List<ToolDefinitionDetails>> tools(@RequestParam long agentId) {
        AgentRuntimeConfig agent = agentRuntimeService.get(agentId);
        return ApiResponse.success(
                HttpStatus.OK,
                "查询成功",
                agentToolRegistry.definitions(agent.toolNames(), agent.mcpServerKeys())
        );
    }

    @GetMapping("/sessions/messages")
    public ApiResponse<List<StoredChatMessage>> messages(
            @RequestParam long agentId,
            @RequestParam String sessionId
    ) {
        agentRuntimeService.get(agentId);
        return ApiResponse.success(
                HttpStatus.OK,
                "查询成功",
                chatHistoryService.getMessages(currentUserService.requireUserId(), agentId, sessionId)
        );
    }

    @DeleteMapping("/sessions")
    public ApiResponse<Void> deleteConversation(
            @RequestParam long agentId,
            @RequestParam String sessionId
    ) {
        agentRuntimeService.get(agentId);
        boolean deleted = chatHistoryService.deleteConversation(
                currentUserService.requireUserId(),
                agentId,
                sessionId
        );
        return ApiResponse.success(
                HttpStatus.OK,
                deleted ? "会话已删除" : "会话不存在或已删除"
        );
    }

    @PostMapping("/messages/cancel")
    public ApiResponse<Boolean> cancelMessage(
            @RequestParam long agentId,
            @RequestParam String sessionId,
            @RequestParam String taskId
    ) {
        agentRuntimeService.get(agentId);
        long userId = currentUserService.requireUserId();
        boolean cancelled = chatHistoryService.ownsConversation(userId, agentId, sessionId)
                && activeGenerationRegistry.cancel(agentId, sessionId, taskId);
        return ApiResponse.success(
                HttpStatus.OK,
                cancelled ? "已终止回答生成" : "当前任务已结束或不存在",
                cancelled
        );
    }

    @PostMapping(
            value = "/messages",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.TEXT_EVENT_STREAM_VALUE + ";charset=UTF-8"
    )
    public Flux<ServerSentEvent<ChatStreamEvent>> sendMessage(
            @RequestParam long agentId,
            @Valid @RequestBody AssistantMessageRequest request,
            HttpServletResponse response
    ) {
        long startedAtNanos = System.nanoTime();
        long userId = currentUserService.requireUserId();
        AgentRuntimeConfig agent = agentRuntimeService.requireActive(agentId);
        String modelName = agent.modelName();
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        chatHistoryService.startTurn(userId, agentId, request.sessionId(), request.taskId(), request.message());
        List<ChatPromptMessage> promptMessages = chatHistoryService.getPromptMessages(
                userId,
                agentId,
                request.sessionId()
        );
        EvaluationTraceContext evaluationTrace = evaluationTraceService.start(
                agentId,
                request.sessionId(),
                request.taskId(),
                assistantService.provider(),
                modelName,
                request.message()
        );
        ActiveGenerationRegistry.ActiveGeneration activeGeneration = activeGenerationRegistry.register(
                agentId,
                request.sessionId(),
                request.taskId()
        );
        StringBuilder assistantContent = new StringBuilder();
        StringBuilder reasoningContent = new StringBuilder();
        ThinkingStepCollector thinkingSteps = new ThinkingStepCollector();
        AtomicReference<TokenUsageDetails> tokenUsage = new AtomicReference<>();
        List<KnowledgeSearchResult> citations = new CopyOnWriteArrayList<>();
        Map<String, ToolExecutionDetails> toolExecutions = new ConcurrentHashMap<>();
        AtomicBoolean terminalPersisted = new AtomicBoolean();

        Flux<ServerSentEvent<ChatStreamEvent>> deltas = Flux.defer(() -> assistantService.streamReply(
                        agent,
                        request.sessionId(),
                        request.taskId(),
                        promptMessages,
                        evaluationTrace
                ))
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
                            userId,
                            agentId,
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
                    completeSkillInvocations(agentId, request.taskId());
                    terminalPersisted.set(true);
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
                    LOGGER.warn("对话处理失败", error);
                    if (terminalPersisted.compareAndSet(false, true)) {
                        persistEvaluationFailure(evaluationTrace, error);
                        failSkillInvocations(agentId, request.taskId(), error);
                    }
                    return Flux.just(event(
                            "error",
                            ChatStreamEvent.error(
                                    readableMessage(error),
                                    request.sessionId(),
                                    request.taskId()
                            )
                    ));
                })
                .takeUntilOther(activeGeneration.cancellationSignal())
                .doFinally(signalType -> {
                    try {
                        boolean cancelled = activeGeneration.cancellationRequested()
                                || signalType == SignalType.CANCEL;
                        if (cancelled && terminalPersisted.compareAndSet(false, true)) {
                            persistCancelledAssistantMessage(
                                    userId,
                                    agentId,
                                    request.sessionId(),
                                    request.taskId(),
                                    modelName,
                                    startedAtNanos,
                                    assistantContent.toString(),
                                    reasoningContent.toString(),
                                    tokenUsage.get(),
                                    citations,
                                    toolExecutions.size(),
                                    thinkingSteps.steps()
                            );
                            persistEvaluationCancellation(
                                    evaluationTrace,
                                    assistantContent.toString(),
                                    tokenUsage.get()
                            );
                            cancelSkillInvocations(agentId, request.taskId());
                        }
                    }
                    finally {
                        activeGeneration.close();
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
            LOGGER.warn("运行追踪保存失败", traceError);
        }
    }

    private void completeSkillInvocations(long agentId, String taskId) {
        try {
            skillInvocationService.complete(agentId, taskId);
        }
        catch (RuntimeException error) {
            LOGGER.warn("Skill 调用记录完成失败", error);
        }
    }

    private void failSkillInvocations(long agentId, String taskId, Throwable failure) {
        try {
            skillInvocationService.fail(agentId, taskId, failure);
        }
        catch (RuntimeException error) {
            LOGGER.warn("Skill 调用失败记录保存失败", error);
        }
    }

    private void cancelSkillInvocations(long agentId, String taskId) {
        try {
            skillInvocationService.cancel(agentId, taskId);
        }
        catch (RuntimeException error) {
            LOGGER.warn("Skill 调用取消记录保存失败", error);
        }
    }

    private void persistEvaluationCancellation(
            EvaluationTraceContext trace,
            String partialResponse,
            TokenUsageDetails usage
    ) {
        try {
            evaluationTraceService.cancel(trace, partialResponse, usage);
        }
        catch (RuntimeException traceError) {
            LOGGER.warn("终止运行追踪保存失败", traceError);
        }
    }

    private void persistCancelledAssistantMessage(
            long userId,
            long agentId,
            String sessionId,
            String taskId,
            String modelName,
            long startedAtNanos,
            String partialResponse,
            String reasoningContent,
            TokenUsageDetails usage,
            List<KnowledgeSearchResult> citations,
            int toolCount,
            List<com.example.lesson01.agent.ThinkingStepDetails> thinkingSteps
    ) {
        try {
            ReasoningTraceDetails partialReasoning = reasoningTrace(
                    modelName,
                    startedAtNanos,
                    citations.size(),
                    toolCount,
                    reasoningContent,
                    thinkingSteps
            );
            ReasoningTraceDetails cancelledReasoning = new ReasoningTraceDetails(
                    "回答已由用户终止，保留终止前生成的内容。",
                    partialReasoning.content(),
                    partialReasoning.model(),
                    partialReasoning.durationMs(),
                    partialReasoning.citationCount(),
                    partialReasoning.toolCount(),
                    partialReasoning.steps()
            );
            String storedContent = partialResponse.isBlank()
                    ? "回答在生成内容前已终止。"
                    : partialResponse.stripTrailing() + "\n\n> 回答已终止。";
            long messageId = chatHistoryService.saveAssistantMessage(
                    userId,
                    agentId,
                    sessionId,
                    taskId,
                    storedContent,
                    usage,
                    cancelledReasoning
            );
            knowledgeService.saveCitations(messageId, citations);
        }
        catch (RuntimeException persistenceError) {
            LOGGER.warn("终止回答保存失败", persistenceError);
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
