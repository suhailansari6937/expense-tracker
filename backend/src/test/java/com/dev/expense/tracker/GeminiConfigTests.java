package com.dev.expense.tracker;

import com.dev.expense.tracker.config.GeminiConfig;
import com.google.genai.Client;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class GeminiConfigTests {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(GeminiConfig.class);

    private void assertDisabled(String... settings) {
        runner.withPropertyValues(settings).run(context -> assertThat(context)
                .hasNotFailed()
                .doesNotHaveBean(Client.class)
                .doesNotHaveBean(ChatModel.class)
                .doesNotHaveBean(ChatClient.class));
    }

    @Test
    void disabledEvenWithKeyAndModel() {
        assertDisabled("GEMINI_FREE_TIER_CONFIRMED=true", "AI_ENABLED=false", "GEMINI_API_KEY=" + UUID.randomUUID(), "GEMINI_MODEL=gemini-3.1-flash-lite");
    }

    @Test
    void enabledWithoutKeyStillStarts() {
        assertDisabled("GEMINI_FREE_TIER_CONFIRMED=true", "AI_ENABLED=true", "GEMINI_API_KEY=", "GEMINI_MODEL=gemini-3.1-flash-lite");
        assertDisabled("GEMINI_FREE_TIER_CONFIRMED=true", "AI_ENABLED=true", "GEMINI_API_KEY=   ", "GEMINI_MODEL=gemini-3.1-flash-lite");
    }

    @Test
    void noImplicitModelFallback() {
        assertDisabled("GEMINI_FREE_TIER_CONFIRMED=true", "AI_ENABLED=true", "GEMINI_API_KEY=" + UUID.randomUUID(), "GEMINI_MODEL=");
    }

    @Test
    void noUnverifiedProjectOrModelSwitch() {
        assertDisabled("AI_ENABLED=true", "GEMINI_API_KEY=" + UUID.randomUUID(),
                "GEMINI_MODEL=gemini-3.1-flash-lite", "GEMINI_FREE_TIER_CONFIRMED=false");
        assertDisabled("AI_ENABLED=true", "GEMINI_API_KEY=" + UUID.randomUUID(),
                "GEMINI_MODEL=other-model", "GEMINI_FREE_TIER_CONFIRMED=true");
    }

    @Test
    void explicitSettingsWireChatWithoutSendingAPrompt() {
        runner.withPropertyValues("GEMINI_FREE_TIER_CONFIRMED=true", "AI_ENABLED=true", "GEMINI_API_KEY=" + UUID.randomUUID(),
                        "GEMINI_MODEL=gemini-3.1-flash-lite")
                .run(context -> assertThat(context)
                        .hasNotFailed()
                        .hasSingleBean(Client.class)
                        .hasSingleBean(ChatModel.class)
                        .hasSingleBean(ChatClient.class));
    }
}
