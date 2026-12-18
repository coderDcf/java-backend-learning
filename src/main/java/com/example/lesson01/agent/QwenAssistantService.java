package com.example.lesson01.agent;

import com.example.lesson01.agent.model.ModelSelectionService;
import com.example.lesson01.agent.history.ChatPromptMessage;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.util.List;

@Service
@ConditionalOnProperty(name = "app.ai.provider", havingValue = "qwen")
public class QwenAssistantService implements AssistantService {
    private static final String SYSTEM_PROMPT = """
            你是一名严谨、耐心的 Java 后端学习助手。
            优先解释原理，再给出可以运行的最小示例。
            对不确定的信息明确说明，不编造 API、配置或执行结果。
            回答使用简体中文，代码、类名和配置项保持原始语言。
            """;

    private final ChatClient chatClient;
    private final AgentProperties properties;
    private final ModelSelectionService modelSelectionService;

    public QwenAssistantService(
            ChatClient.Builder chatClientBuilder,
            AgentProperties properties,
            ModelSelectionService modelSelectionService
    ) {
        this.chatClient = chatClientBuilder.build();
        this.properties = properties;
        this.modelSelectionService = modelSelectionService;
    }

    @Override
    public Flux<String> streamReply(List<ChatPromptMessage> messages) {
        if (!properties.isQwenConfigured()) {
            return Flux.error(new IllegalStateException("尚未配置 DASHSCOPE_API_KEY"));
        }

        List<Message> promptMessages = messages.stream()
                .map(message -> "ASSISTANT".equals(message.role())
                        ? new AssistantMessage(message.content())
                        : new UserMessage(message.content()))
                .map(Message.class::cast)
                .toList();

        return chatClient.prompt()
                .system(SYSTEM_PROMPT)
                .messages(promptMessages)
                .options(OpenAiChatOptions.builder()
                        .model(modelSelectionService.currentModel())
                        .build())
                .stream()
                .content()
                .filter(content -> content != null && !content.isEmpty());
    }

    @Override
    public String provider() {
        return "qwen";
    }
}
