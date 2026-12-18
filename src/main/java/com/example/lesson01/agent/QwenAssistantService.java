package com.example.lesson01.agent;

import com.example.lesson01.agent.model.ModelSelectionService;
import com.example.lesson01.agent.history.ChatPromptMessage;
import com.example.lesson01.agent.prompt.SystemPromptService;
import com.example.lesson01.agent.tool.LocalToolRegistry;
import com.example.lesson01.agent.tool.ToolCallEvent;
import com.example.lesson01.agent.tool.ToolRunContext;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

@Service
@ConditionalOnProperty(name = "app.ai.provider", havingValue = "qwen")
public class QwenAssistantService implements AssistantService {
    private final ChatClient chatClient;
    private final AgentProperties properties;
    private final ModelSelectionService modelSelectionService;
    private final SystemPromptService systemPromptService;
    private final LocalToolRegistry localToolRegistry;

    public QwenAssistantService(
            ChatClient.Builder chatClientBuilder,
            AgentProperties properties,
            ModelSelectionService modelSelectionService,
            SystemPromptService systemPromptService,
            LocalToolRegistry localToolRegistry
    ) {
        this.chatClient = chatClientBuilder.build();
        this.properties = properties;
        this.modelSelectionService = modelSelectionService;
        this.systemPromptService = systemPromptService;
        this.localToolRegistry = localToolRegistry;
    }

    @Override
    public Flux<AssistantReplyEvent> streamReply(
            String sessionId,
            String taskId,
            List<ChatPromptMessage> messages
    ) {
        if (!properties.isQwenConfigured()) {
            return Flux.error(new IllegalStateException("尚未配置 DASHSCOPE_API_KEY"));
        }

        List<Message> promptMessages = messages.stream()
                .map(message -> "ASSISTANT".equals(message.role())
                        ? new AssistantMessage(message.content())
                        : new UserMessage(message.content()))
                .map(Message.class::cast)
                .toList();

        Sinks.Many<AssistantReplyEvent> toolEvents = Sinks.many().replay().all();
        ToolRunContext toolRunContext = new ToolRunContext(
                sessionId,
                taskId,
                event -> toolEvents.tryEmitNext(toAssistantEvent(event))
        );
        AtomicReference<TokenUsageDetails> tokenUsage = new AtomicReference<>();

        Flux<AssistantReplyEvent> modelEvents = chatClient.prompt()
                .system(systemPromptService.currentPrompt())
                .messages(promptMessages)
                .options(OpenAiChatOptions.builder()
                        .model(modelSelectionService.currentModel())
                        .streamUsage(true)
                        .build())
                .toolCallbacks(localToolRegistry.callbacks())
                .toolContext(Map.of(ToolRunContext.CONTEXT_KEY, toolRunContext))
                .stream()
                .chatResponse()
                .doOnNext(response -> captureUsage(response, tokenUsage))
                .map(this::responseContent)
                .filter(chunk -> chunk != null && !chunk.isEmpty())
                .map(AssistantReplyEvent::delta)
                .concatWith(Flux.defer(() -> {
                    TokenUsageDetails usage = tokenUsage.get();
                    return usage == null ? Flux.empty() : Flux.just(AssistantReplyEvent.usage(usage));
                }))
                .doFinally(signalType -> toolEvents.tryEmitComplete());

        return Flux.merge(toolEvents.asFlux(), modelEvents);
    }

    @Override
    public String provider() {
        return "qwen";
    }

    private AssistantReplyEvent toAssistantEvent(ToolCallEvent event) {
        return switch (event.type()) {
            case STARTED -> AssistantReplyEvent.toolStarted(event.execution());
            case COMPLETED -> AssistantReplyEvent.toolCompleted(event.execution());
            case FAILED -> AssistantReplyEvent.toolFailed(event.execution());
        };
    }

    private void captureUsage(
            ChatResponse response,
            AtomicReference<TokenUsageDetails> tokenUsage
    ) {
        Usage usage = response.getMetadata().getUsage();
        if (usage == null) {
            return;
        }
        TokenUsageDetails current = TokenUsageDetails.from(usage);
        if (!current.hasTokens()) {
            return;
        }
        tokenUsage.accumulateAndGet(
                current,
                (previous, next) -> previous == null || next.totalTokens() >= previous.totalTokens()
                        ? next
                        : previous
        );
    }

    private String responseContent(ChatResponse response) {
        if (response.getResult() == null || response.getResult().getOutput() == null) {
            return "";
        }
        return response.getResult().getOutput().getText();
    }
}
