package com.example.lesson01.agent.model;

import com.example.lesson01.agent.AgentProperties;
import com.example.lesson01.observability.ExternalCallMetrics;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class ModelCatalogService {
    private static final Duration CACHE_DURATION = Duration.ofMinutes(5);
    private static final Set<String> TEXT_MODEL_PREFIXES = Set.of("qwen-", "qwen3", "qwen4", "deepseek-", "glm-");
    private static final List<ModelOption> STUB_MODELS = List.of(
            new ModelOption("qwen3.7-plus", "Qwen", "均衡"),
            new ModelOption("qwen3.7-max", "Qwen", "高能力"),
            new ModelOption("qwen3.6-flash", "Qwen", "快速")
    );

    private final AgentProperties properties;
    private final RestClient restClient;
    private final ExternalCallMetrics externalCallMetrics;
    private volatile List<ModelOption> cachedModels = List.of();
    private volatile Instant cacheExpiresAt = Instant.EPOCH;

    public ModelCatalogService(
            AgentProperties properties,
            RestClient.Builder restClientBuilder,
            org.springframework.core.env.Environment environment,
            ExternalCallMetrics externalCallMetrics
    ) {
        this.properties = properties;
        String baseUrl = environment.getRequiredProperty("spring.ai.openai.base-url");
        this.restClient = restClientBuilder
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + properties.apiKey())
                .baseUrl(baseUrl)
                .build();
        this.externalCallMetrics = externalCallMetrics;
    }

    public List<ModelOption> availableModels(boolean refresh) {
        if (!properties.isQwenConfigured()) {
            return STUB_MODELS;
        }

        Instant now = Instant.now();
        if (!refresh && !cachedModels.isEmpty() && now.isBefore(cacheExpiresAt)) {
            return cachedModels;
        }

        TokenPlanModelsResponse response = externalCallMetrics.observe(
                "ai",
                "models.list",
                () -> restClient.get()
                        .uri("/v1/models")
                        .retrieve()
                        .body(TokenPlanModelsResponse.class)
        );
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
