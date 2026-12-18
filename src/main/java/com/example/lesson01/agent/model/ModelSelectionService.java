package com.example.lesson01.agent.model;

import com.example.lesson01.agent.AgentProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

@Service
public class ModelSelectionService {
    private static final String AGENT_SLUG = "java-learning-assistant";
    private static final Duration CACHE_DURATION = Duration.ofMinutes(5);
    private static final Set<String> TEXT_MODEL_PREFIXES = Set.of("qwen-", "qwen3", "qwen4", "deepseek-", "glm-");
    private static final List<ModelOption> STUB_MODELS = List.of(
            new ModelOption("qwen3.7-plus", "Qwen", "均衡"),
            new ModelOption("qwen3.7-max", "Qwen", "高能力"),
            new ModelOption("qwen3.6-flash", "Qwen", "快速")
    );

    private final AgentProperties properties;
    private final JdbcTemplate jdbcTemplate;
    private final RestClient restClient;
    private final AtomicReference<String> currentModel;
    private volatile List<ModelOption> cachedModels = List.of();
    private volatile Instant cacheExpiresAt = Instant.EPOCH;
    private volatile boolean persistedModelLoaded;

    public ModelSelectionService(
            AgentProperties properties,
            JdbcTemplate jdbcTemplate,
            RestClient.Builder restClientBuilder,
            org.springframework.core.env.Environment environment
    ) {
        this.properties = properties;
        this.jdbcTemplate = jdbcTemplate;
        this.currentModel = new AtomicReference<>(properties.model());

        String baseUrl = environment.getRequiredProperty("spring.ai.openai.base-url");
        this.restClient = restClientBuilder
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + properties.apiKey())
                .baseUrl(baseUrl)
                .build();
    }

    public String currentModel() {
        loadPersistedModel();
        return currentModel.get();
    }

    public List<ModelOption> availableModels(boolean refresh) {
        if (!properties.isQwenConfigured()) {
            return STUB_MODELS;
        }

        Instant now = Instant.now();
        if (!refresh && !cachedModels.isEmpty() && now.isBefore(cacheExpiresAt)) {
            return cachedModels;
        }

        TokenPlanModelsResponse response = restClient.get()
                .uri("/v1/models")
                .retrieve()
                .body(TokenPlanModelsResponse.class);

        if (response == null || response.data() == null) {
            throw new IllegalStateException("Token Plan 未返回模型列表");
        }

        List<ModelOption> models = response.data().stream()
                .map(TokenPlanModel::id)
                .filter(this::isTextModel)
                .map(this::toModelOption)
                .sorted(Comparator
                        .comparingInt((ModelOption model) -> providerOrder(model.provider()))
                        .thenComparing(ModelOption::id))
                .toList();

        if (models.isEmpty()) {
            throw new IllegalStateException("Token Plan 中没有可用于对话的文本模型");
        }

        cachedModels = models;
        cacheExpiresAt = now.plus(CACHE_DURATION);
        return models;
    }

    public String selectModel(String modelId) {
        String requestedModel = modelId == null ? "" : modelId.trim();
        boolean available = availableModels(false).stream()
                .anyMatch(model -> model.id().equals(requestedModel));
        if (!available) {
            throw new IllegalArgumentException("当前 Token Plan 不支持模型: " + requestedModel);
        }

        currentModel.set(requestedModel);
        jdbcTemplate.update(
                "UPDATE agent_config SET model_name = ?, updated_at = CURRENT_TIMESTAMP(6) WHERE slug = ?",
                requestedModel,
                AGENT_SLUG
        );
        persistedModelLoaded = true;
        return requestedModel;
    }

    private synchronized void loadPersistedModel() {
        if (persistedModelLoaded) {
            return;
        }

        List<String> models = jdbcTemplate.query(
                "SELECT model_name FROM agent_config WHERE slug = ?",
                (resultSet, rowNumber) -> resultSet.getString("model_name"),
                AGENT_SLUG
        );
        if (!models.isEmpty() && models.getFirst() != null && !models.getFirst().isBlank()) {
            currentModel.set(models.getFirst());
        }
        persistedModelLoaded = true;
    }

    private boolean isTextModel(String modelId) {
        String normalized = modelId.toLowerCase(Locale.ROOT);
        boolean supportedFamily = TEXT_MODEL_PREFIXES.stream().anyMatch(normalized::startsWith);
        boolean mediaModel = normalized.contains("image")
                || normalized.contains("audio")
                || normalized.contains("video")
                || normalized.contains("asr")
                || normalized.contains("tts")
                || normalized.contains("realtime");
        return supportedFamily && !mediaModel;
    }

    private ModelOption toModelOption(String modelId) {
        String normalized = modelId.toLowerCase(Locale.ROOT);
        String provider = normalized.startsWith("qwen")
                ? "Qwen"
                : normalized.startsWith("deepseek") ? "DeepSeek" : "GLM";
        String profile = normalized.contains("flash")
                ? "快速"
                : normalized.contains("max") || normalized.contains("pro") ? "高能力" : "均衡";
        return new ModelOption(modelId, provider, profile);
    }

    private int providerOrder(String provider) {
        return switch (provider) {
            case "Qwen" -> 0;
            case "DeepSeek" -> 1;
            default -> 2;
        };
    }

    private record TokenPlanModelsResponse(List<TokenPlanModel> data) {
    }

    private record TokenPlanModel(String id) {
    }
}
