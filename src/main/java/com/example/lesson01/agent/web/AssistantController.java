package com.example.lesson01.agent.web;

import com.example.lesson01.agent.AgentProperties;
import com.example.lesson01.agent.AssistantService;
import com.example.lesson01.agent.history.ChatHistoryService;
import com.example.lesson01.agent.history.ConversationSummary;
import com.example.lesson01.agent.history.StoredChatMessage;
import com.example.lesson01.agent.model.ModelSelectionService;
import com.example.lesson01.web.ApiResponse;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.List;

@RestController
@RequestMapping("/api/assistant")
public class AssistantController {
    private static final Logger LOGGER = LoggerFactory.getLogger(AssistantController.class);

    private final AssistantService assistantService;
    private final AgentProperties properties;
    private final ModelSelectionService modelSelectionService;
    private final ChatHistoryService chatHistoryService;

    public AssistantController(
            AssistantService assistantService,
            AgentProperties properties,
            ModelSelectionService modelSelectionService,
            ChatHistoryService chatHistoryService
    ) {
        this.assistantService = assistantService;
        this.properties = properties;
        this.modelSelectionService = modelSelectionService;
        this.chatHistoryService = chatHistoryService;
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

    @GetMapping("/sessions")
    public ApiResponse<List<ConversationSummary>> sessions() {
        return ApiResponse.success(HttpStatus.OK, "查询成功", chatHistoryService.listConversations());
    }

    @GetMapping("/sessions/{sessionId}/messages")
    public ApiResponse<List<StoredChatMessage>> messages(@PathVariable String sessionId) {
        return ApiResponse.success(HttpStatus.OK, "查询成功", chatHistoryService.getMessages(sessionId));
    }

    @PostMapping(
            value = "/messages",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.TEXT_EVENT_STREAM_VALUE
    )
    public Flux<ServerSentEvent<ChatStreamEvent>> sendMessage(
            @Valid @RequestBody AssistantMessageRequest request
    ) {
        chatHistoryService.startTurn(request.sessionId(), request.taskId(), request.message());
        StringBuilder assistantContent = new StringBuilder();

        Flux<ServerSentEvent<ChatStreamEvent>> deltas = assistantService
                .streamReply(chatHistoryService.getPromptMessages(request.sessionId()))
                .doOnNext(assistantContent::append)
                .map(content -> event(
                        "message.delta",
                        ChatStreamEvent.delta(content, request.sessionId(), request.taskId())
                ));

        Mono<ServerSentEvent<ChatStreamEvent>> completed = Mono.fromCallable(() -> {
                    chatHistoryService.saveAssistantMessage(
                            request.sessionId(),
                            request.taskId(),
                            assistantContent.toString()
                    );
                    return event(
                            "message.completed",
                            ChatStreamEvent.completed(request.sessionId(), request.taskId())
                    );
                })
                .subscribeOn(Schedulers.boundedElastic());

        return deltas.concatWith(completed)
                .onErrorResume(error -> {
                    LOGGER.warn("对话处理失败: {}: {}", error.getClass().getSimpleName(), error.getMessage());
                    return Flux.just(event(
                            "error",
                            ChatStreamEvent.error(
                                    readableMessage(error),
                                    request.sessionId(),
                                    request.taskId()
                            )
                    ));
                });
    }

    private ServerSentEvent<ChatStreamEvent> event(String name, ChatStreamEvent data) {
        return ServerSentEvent.<ChatStreamEvent>builder()
                .event(name)
                .data(data)
                .build();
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
}
