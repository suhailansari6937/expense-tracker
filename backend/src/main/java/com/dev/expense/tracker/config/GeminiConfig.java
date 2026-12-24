package com.dev.expense.tracker.config;

import com.google.genai.Client;
import com.google.genai.types.HttpOptions;
import com.google.genai.types.HttpRetryOptions;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.google.genai.GoogleGenAiChatModel;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.util.StringUtils;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "app.ai.enabled", havingValue = "true")
@Conditional(GeminiConfig.HasSettings.class)
public class GeminiConfig {

    static class HasSettings implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            var env = context.getEnvironment();
            return env.getProperty("app.ai.free-tier-confirmed", Boolean.class, false)
                    && StringUtils.hasText(env.getProperty("spring.ai.google.genai.api-key"))
                    && "gemini-3.1-flash-lite".equals(env.getProperty("spring.ai.google.genai.chat.model"));
        }
    }

    @Bean
    Client geminiClient(@Value("${spring.ai.google.genai.api-key}") String key) {
        // Never fall back to Vertex AI or application default credentials.
        var http = HttpOptions.builder().timeout(10_000)
                .retryOptions(HttpRetryOptions.builder().attempts(1).build()).build();
        return Client.builder().vertexAI(false).apiKey(key.trim()).httpOptions(http).build();
    }

    @Bean
    GoogleGenAiChatModel geminiChatModel(Client client,
            @Value("${spring.ai.google.genai.chat.model}") String model) {
        return GoogleGenAiChatModel.builder()
                .genAiClient(client)
                .retryTemplate(new RetryTemplate(failure -> false))
                .options(GoogleGenAiChatOptions.builder().model(model.trim())
                        .maxOutputTokens(512).responseMimeType("application/json").build())
                .build();
    }

    @Bean
    ChatClient geminiChatClient(GoogleGenAiChatModel model) {
        return ChatClient.create(model);
    }
}
