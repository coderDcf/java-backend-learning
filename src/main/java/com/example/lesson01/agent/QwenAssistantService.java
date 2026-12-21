package com.example.lesson01.agent;

import com.example.lesson01.agent.model.ModelSelectionService;
import com.example.lesson01.agent.history.ChatPromptMessage;
import com.example.lesson01.agent.prompt.SystemPromptService;
import com.example.lesson01.agent.tool.LocalToolRegistry;
import com.example.lesson01.agent.tool.ToolCallEvent;
import com.example.lesson01.agent.tool.ToolRunContext;
import com.example.lesson01.knowledge.KnowledgeSearchResult;
import com.example.lesson01.knowledge.KnowledgeService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

@Service
@ConditionalOnProperty(name = "app.ai.provider", havingValue = "qwen")
public class QwenAssistantService implements AssistantService {
    private static final Logger LOGGER = LoggerFactory.getLogger(QwenAssistantService.class);

    private final ChatClient chatClient;
    private final AgentProperties properties;
    private final ModelSelectionService modelSelectionService;
    private final SystemPromptService systemPromptService;
    private final LocalToolRegistry localToolRegistry;
    private final KnowledgeService knowledgeService;

    public QwenAssistantService(
            ChatClient.Builder chatClientBuilder,
            AgentProperties properties,
            ModelSelectionService modelSelectionService,
            SystemPromptService systemPromptService,
            LocalToolRegistry localToolRegistry,
            KnowledgeService knowledgeService
    ) {
        this.chatClient = chatClientBuilder.build();
        this.properties = properties;
        this.modelSelectionService = modelSelectionService;
        this.systemPromptService = systemPromptService;
        this.localToolRegistry = localToolRegistry;
        this.knowledgeService = knowledgeService;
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

        List<KnowledgeSearchResult> citations = retrieveKnowledge(messages);
        List<Message> promptMessages = buildPromptMessages(messages, citations);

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

        return Flux.concat(
                Flux.fromIterable(citations).map(AssistantReplyEvent::citation),
                Flux.merge(toolEvents.asFlux(), modelEvents)
        );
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

    private List<KnowledgeSearchResult> retrieveKnowledge(List<ChatPromptMessage> messages) {
        String query = messages.reversed().stream()
                .filter(message -> "USER".equals(message.role()))
                .map(ChatPromptMessage::content)
                .findFirst()
                .orElse("");
        if (query.isBlank()) {
            return List.of();
        }
        try {
            return knowledgeService.searchDefault(query).stream().limit(4).toList();
        }
        catch (Exception error) {
            LOGGER.warn("知识库检索失败，当前对话将不使用 RAG: {}", error.getMessage());
            return List.of();
        }
    }

    private List<Message> buildPromptMessages(
            List<ChatPromptMessage> messages,
            List<KnowledgeSearchResult> citations
    ) {
        List<Message> promptMessages = new ArrayList<>();
        int lastUserIndex = -1;
        for (ChatPromptMessage message : messages) {
            if ("ASSISTANT".equals(message.role())) {
                promptMessages.add(new AssistantMessage(message.content()));
            }
            else {
                promptMessages.add(new UserMessage(message.content()));
                lastUserIndex = promptMessages.size() - 1;
            }
        }
        if (!citations.isEmpty() && lastUserIndex >= 0) {
            String original = messages.reversed().stream()
                    .filter(message -> "USER".equals(message.role()))
                    .map(ChatPromptMessage::content)
                    .findFirst()
                    .orElse("");
            promptMessages.set(lastUserIndex, new UserMessage(original + knowledgeContext(citations)));
        }
        return promptMessages;
    }

    private String knowledgeContext(List<KnowledgeSearchResult> citations) {
        StringBuilder context = new StringBuilder("\n\n[知识库参考资料]\n");
        context.append("请只选用与问题相关的片段，并在使用资料的结论后标注对应的 [序号]。\n");
        for (int index = 0; index < citations.size(); index++) {
            KnowledgeSearchResult citation = citations.get(index);
            context.append('[').append(index + 1).append("] 来源：")
                    .append(citation.fileName()).append('\n')
                    .append(citation.excerpt()).append("\n\n");
        }
        return context.toString();
    }
}
