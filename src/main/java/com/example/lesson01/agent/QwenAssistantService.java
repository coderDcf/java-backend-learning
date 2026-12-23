package com.example.lesson01.agent;

import com.example.lesson01.agent.history.ChatPromptMessage;
import com.example.lesson01.agent.runtime.AgentRuntimeConfig;
import com.example.lesson01.agent.skill.SkillToolRegistry;
import com.example.lesson01.agent.tool.AgentToolRegistry;
import com.example.lesson01.agent.tool.ToolCallEvent;
import com.example.lesson01.agent.tool.ToolRunContext;
import com.example.lesson01.evaluation.EvaluationTraceContext;
import com.example.lesson01.evaluation.EvaluationTraceService;
import com.example.lesson01.knowledge.KnowledgeProperties;
import com.example.lesson01.knowledge.KnowledgeRelevanceRanker;
import com.example.lesson01.knowledge.KnowledgeSearchResult;
import com.example.lesson01.knowledge.KnowledgeService;
import com.example.lesson01.observability.ExternalCallMetrics;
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
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicInteger;

@Service
@ConditionalOnProperty(name = "app.ai.provider", havingValue = "qwen")
public class QwenAssistantService implements AssistantService {
    private static final Logger LOGGER = LoggerFactory.getLogger(QwenAssistantService.class);
    private static final String SKILL_ACTIVATION_GUIDANCE = """

            可用 Skill 会以 activate_skill_* 工具提供。只有当用户意图确实匹配时才调用；
            调用后必须遵循工具返回的 instructions，未调用的 Skill 不得视为已启用。
            """;

    private final ChatClient chatClient;
    private final AgentProperties properties;
    private final AgentToolRegistry agentToolRegistry;
    private final KnowledgeService knowledgeService;
    private final KnowledgeProperties knowledgeProperties;
    private final KnowledgeRetrievalGate knowledgeRetrievalGate;
    private final KnowledgeContextBudgeter knowledgeContextBudgeter;
    private final KnowledgeRelevanceRanker knowledgeRelevanceRanker;
    private final EvaluationTraceService evaluationTraceService;
    private final SkillToolRegistry skillToolRegistry;
    private final ExternalCallMetrics externalCallMetrics;

    public QwenAssistantService(
            ChatClient.Builder chatClientBuilder,
            AgentProperties properties,
            AgentToolRegistry agentToolRegistry,
            KnowledgeService knowledgeService,
            KnowledgeProperties knowledgeProperties,
            KnowledgeRetrievalGate knowledgeRetrievalGate,
            KnowledgeContextBudgeter knowledgeContextBudgeter,
            EvaluationTraceService evaluationTraceService,
            SkillToolRegistry skillToolRegistry,
            ExternalCallMetrics externalCallMetrics
    ) {
        this.chatClient = chatClientBuilder.build();
        this.properties = properties;
        this.agentToolRegistry = agentToolRegistry;
        this.knowledgeService = knowledgeService;
        this.knowledgeProperties = knowledgeProperties;
        this.knowledgeRetrievalGate = knowledgeRetrievalGate;
        this.knowledgeContextBudgeter = knowledgeContextBudgeter;
        this.knowledgeRelevanceRanker = new KnowledgeRelevanceRanker(knowledgeProperties.relevance());
        this.evaluationTraceService = evaluationTraceService;
        this.skillToolRegistry = skillToolRegistry;
        this.externalCallMetrics = externalCallMetrics;
    }

    @Override
    public Flux<AssistantReplyEvent> streamReply(
            AgentRuntimeConfig agent,
            String sessionId,
            String taskId,
            List<ChatPromptMessage> messages,
            EvaluationTraceContext trace
    ) {
        if (!properties.isQwenConfigured()) {
            return Flux.error(new IllegalStateException("尚未配置 DASHSCOPE_API_KEY"));
        }

        String query = latestUserMessage(messages);
        if (query.isBlank()) {
            return streamModelReply(agent, sessionId, taskId, messages, List.of(), trace);
        }

        List<Long> knowledgeBaseIds = agent.knowledgeBaseIds() == null
                ? List.of()
                : agent.knowledgeBaseIds();
        KnowledgeRetrievalGate.Decision retrievalDecision = knowledgeRetrievalGate.decide(
                knowledgeBaseIds,
                query
        );
        if (!retrievalDecision.shouldRetrieve()) {
            evaluationTraceService.record(
                    trace,
                    "KNOWLEDGE_SKIPPED",
                    "knowledge",
                    "规则 Gate 跳过知识库检索",
                    Map.of(
                            "query", query,
                            "reason", retrievalDecision.reason(),
                            "knowledgeBaseIds", knowledgeBaseIds
                    )
            );
            return streamModelReply(agent, sessionId, taskId, messages, List.of(), trace);
        }

        KnowledgeTraceDetails started = KnowledgeTraceDetails.started("knowledge-1", query);
        evaluationTraceService.record(trace, "KNOWLEDGE_QUERY", "knowledge", "发起知识库检索", Map.of(
                "query", query,
                "gateReason", retrievalDecision.reason(),
                "topK", knowledgeProperties.topK(),
                "similarityThreshold", knowledgeProperties.similarityThreshold(),
                "contextTokenBudget", agent.ragContextTokenBudget()
        ));
        return Flux.concat(
                Flux.just(AssistantReplyEvent.knowledge("knowledge.started", started)),
                Flux.defer(() -> {
                    KnowledgeRetrieval retrieval = retrieveKnowledge(agent, query, trace, started);
                    Flux<AssistantReplyEvent> resultEvents = Flux.concat(
                            Flux.fromIterable(retrieval.citations()).map(AssistantReplyEvent::citation),
                            Flux.just(AssistantReplyEvent.knowledge(
                                    retrieval.completed().status().equals("FAILED")
                                            ? "knowledge.failed"
                                            : "knowledge.completed",
                                    retrieval.completed()
                            ))
                    );
                    return Flux.concat(
                            resultEvents,
                            streamModelReply(
                                    agent,
                                    sessionId,
                                    taskId,
                                    messages,
                                    retrieval.citations(),
                                    trace
                            )
                    );
                })
        );
    }

    private Flux<AssistantReplyEvent> streamModelReply(
            AgentRuntimeConfig agent,
            String sessionId,
            String taskId,
            List<ChatPromptMessage> messages,
            List<KnowledgeSearchResult> citations,
            EvaluationTraceContext trace
    ) {
        List<Message> promptMessages = buildPromptMessages(messages, citations);
        String systemPrompt = agent.skills().isEmpty()
                ? agent.systemPrompt()
                : agent.systemPrompt().strip() + SKILL_ACTIVATION_GUIDANCE;
        String model = agent.modelName();
        List<ToolCallback> toolCallbacks = new ArrayList<>(
                agentToolRegistry.callbacks(agent.toolNames(), agent.mcpServerKeys())
        );
        toolCallbacks.addAll(skillToolRegistry.callbacks(agent));
        evaluationTraceService.record(
                trace,
                "MODEL_REQUEST",
                "model",
                "发送模型请求",
                modelRequestPayload(agent, systemPrompt, model, promptMessages)
        );

        Sinks.Many<AssistantReplyEvent> toolEvents = Sinks.many().replay().all();
        ToolRunContext toolRunContext = new ToolRunContext(
                agent.id(),
                sessionId,
                taskId,
                event -> toolEvents.tryEmitNext(toAssistantEvent(event))
        );
        AtomicReference<TokenUsageDetails> tokenUsage = new AtomicReference<>();
        AtomicInteger responseChunkIndex = new AtomicInteger();
        AtomicInteger responseCharacterCount = new AtomicInteger();
        AtomicInteger reasoningCharacterCount = new AtomicInteger();
        AtomicBoolean responseStarted = new AtomicBoolean();

        Flux<AssistantReplyEvent> modelEvents = externalCallMetrics.observeFlux(
                "ai",
                "chat.stream",
                () -> chatClient.prompt()
                        .system(systemPrompt)
                        .messages(promptMessages)
                        .options(OpenAiChatOptions.builder()
                                .model(model)
                                .streamUsage(true)
                                .build())
                        .toolCallbacks(toolCallbacks)
                        .toolContext(Map.of(ToolRunContext.CONTEXT_KEY, toolRunContext))
                        .stream()
                        .chatResponse()
        )
                .doOnCancel(() -> LOGGER.info(
                        "已取消上游模型请求: agentId={}, sessionId={}, taskId={}",
                        agent.id(),
                        sessionId,
                        taskId
                ))
                .doOnNext(response -> {
                    int chunkIndex = responseChunkIndex.incrementAndGet();
                    String content = responseContent(response);
                    String reasoningContent = responseReasoningContent(response);
                    responseCharacterCount.addAndGet(content.length());
                    reasoningCharacterCount.addAndGet(reasoningContent.length());
                    if (responseStarted.compareAndSet(false, true)) {
                        evaluationTraceService.record(
                                trace,
                                "MODEL_RESPONSE_STARTED",
                                "model",
                                "模型开始返回流式响应",
                                Map.of("firstChunkIndex", chunkIndex)
                        );
                    }
                })
                .doOnComplete(() -> evaluationTraceService.record(
                        trace,
                        "MODEL_RESPONSE_COMPLETED",
                        "model",
                        "模型流式响应接收完成",
                        Map.of(
                                "chunkCount", responseChunkIndex.get(),
                                "responseCharacters", responseCharacterCount.get(),
                                "reasoningCharacters", reasoningCharacterCount.get()
                        )
                ))
                .doOnNext(response -> captureUsage(response, tokenUsage))
                .concatMap(response -> {
                    List<AssistantReplyEvent> events = new ArrayList<>();
                    String reasoningContent = responseReasoningContent(response);
                    if (!reasoningContent.isEmpty()) {
                        events.add(AssistantReplyEvent.reasoningDelta(reasoningContent));
                    }
                    String content = responseContent(response);
                    if (!content.isEmpty()) {
                        events.add(AssistantReplyEvent.delta(content));
                    }
                    return Flux.fromIterable(events);
                })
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

    private String responseReasoningContent(ChatResponse response) {
        if (response.getResult() == null || response.getResult().getOutput() == null) {
            return "";
        }
        Object value = response.getResult().getOutput().getMetadata().get("reasoningContent");
        return value instanceof String content ? content : "";
    }

    private KnowledgeRetrieval retrieveKnowledge(
            AgentRuntimeConfig agent,
            String query,
            EvaluationTraceContext trace,
            KnowledgeTraceDetails started
    ) {
        long startedAt = System.nanoTime();
        try {
            List<KnowledgeSearchResult> candidates = knowledgeService.searchBound(
                            agent.knowledgeBaseIds(),
                            query
                    );
            KnowledgeRelevanceRanker.Assessment relevance = knowledgeRelevanceRanker.assess(
                    query,
                    candidates
            );
            KnowledgeContextBudgeter.Selection selection = knowledgeContextBudgeter.select(
                    relevance.accepted(),
                    agent.ragContextTokenBudget()
            );
            List<KnowledgeSearchResult> results = selection.citations();
            evaluationTraceService.record(
                    trace,
                    "KNOWLEDGE_RESULT",
                    "knowledge",
                    "知识库返回 " + results.size() + " 个片段",
                    Map.of(
                            "query", query,
                            "knowledgeBaseIds", agent.knowledgeBaseIds(),
                            "candidateCount", candidates.size(),
                            "relevantCount", relevance.accepted().size(),
                            "count", results.size(),
                            "contextTokenBudget", agent.ragContextTokenBudget(),
                            "contextEstimatedTokens", selection.estimatedTokens(),
                            "relevance", relevance.traceDetails(),
                            "results", results
                    ),
                    elapsedMillis(startedAt)
            );
            return new KnowledgeRetrieval(
                    results,
                    started.completed(results.size(), elapsedMillis(startedAt))
            );
        }
        catch (Exception error) {
            LOGGER.warn("知识库检索失败，当前对话将不使用 RAG", error);
            evaluationTraceService.record(
                    trace,
                    "KNOWLEDGE_FAILED",
                    "knowledge",
                    "知识库检索失败",
                    Map.of(
                            "query", query,
                            "errorType", error.getClass().getName(),
                            "message", error.getMessage() == null ? "" : error.getMessage()
                    ),
                    elapsedMillis(startedAt)
            );
            String message = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
            return new KnowledgeRetrieval(
                    List.of(),
                    started.failed(message, elapsedMillis(startedAt))
            );
        }
    }

    private String latestUserMessage(List<ChatPromptMessage> messages) {
        return messages.reversed().stream()
                .filter(message -> "USER".equals(message.role()))
                .map(ChatPromptMessage::content)
                .findFirst()
                .orElse("");
    }

    private Map<String, Object> modelRequestPayload(
            AgentRuntimeConfig agent,
            String systemPrompt,
            String model,
            List<Message> promptMessages
    ) {
        List<Map<String, Object>> messagePayloads = promptMessages.stream()
                .map(message -> {
                    Map<String, Object> payload = new LinkedHashMap<>();
                    payload.put("role", message instanceof AssistantMessage ? "assistant" : "user");
                    payload.put("content", message.getText());
                    return payload;
                })
                .toList();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("provider", "openai-compatible");
        payload.put("model", model);
        payload.put("stream", true);
        payload.put("streamUsage", true);
        payload.put("system", systemPrompt);
        payload.put("skills", agent.skills().stream().map(skill -> Map.of(
                "id", skill.id(),
                "key", skill.key(),
                "name", skill.name(),
                "priority", skill.priority(),
                "activationTool", "activate_skill_" + skill.key().replace('-', '_')
        )).toList());
        payload.put("messages", messagePayloads);
        List<Object> toolDefinitions = new ArrayList<>(
                agentToolRegistry.definitions(agent.toolNames(), agent.mcpServerKeys())
        );
        toolDefinitions.addAll(skillToolRegistry.definitions(agent));
        payload.put("tools", toolDefinitions);
        return payload;
    }

    private long elapsedMillis(long startedAt) {
        return Math.max(0, (System.nanoTime() - startedAt) / 1_000_000);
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
            promptMessages.set(lastUserIndex, new UserMessage(
                    original + knowledgeContextBudgeter.render(citations)
            ));
        }
        return promptMessages;
    }

    private record KnowledgeRetrieval(
            List<KnowledgeSearchResult> citations,
            KnowledgeTraceDetails completed
    ) {
    }
}
