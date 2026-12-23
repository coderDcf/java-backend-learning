package com.example.lesson01.observability;

import com.example.lesson01.agent.AgentProperties;
import com.example.lesson01.agent.model.ModelCatalogService;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

@Component("aiProvider")
public class AiProviderHealthIndicator implements HealthIndicator {
    private final AgentProperties properties;
    private final ModelCatalogService modelCatalogService;

    public AiProviderHealthIndicator(
            AgentProperties properties,
            ModelCatalogService modelCatalogService
    ) {
        this.properties = properties;
        this.modelCatalogService = modelCatalogService;
    }

    @Override
    public Health health() {
        String provider = properties.provider() == null ? "stub" : properties.provider();
        if (!"qwen".equalsIgnoreCase(provider)) {
            return Health.up().withDetail("provider", provider).build();
        }
        if (!properties.isQwenConfigured()) {
            return Health.down()
                    .withDetail("provider", provider)
                    .withDetail("reason", "DASHSCOPE_API_KEY 未配置")
                    .build();
        }
        try {
            int modelCount = modelCatalogService.availableModels(false).size();
            return Health.up()
                    .withDetail("provider", provider)
                    .withDetail("availableModels", modelCount)
                    .build();
        }
        catch (RuntimeException error) {
            return Health.down(error).withDetail("provider", provider).build();
        }
    }
}
