package com.resumefit.llm;

import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.ResponseFormat;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;

import java.util.List;

/** Spring AI / OpenAI implementation of {@link LlmGateway}. */
@Component
@RequiredArgsConstructor
public class SpringAiLlmGateway implements LlmGateway {

    private final ChatModel chatModel;
    private final EmbeddingModel embeddingModel;
    private final LlmProperties props;

    @Override
    public LlmCompletion complete(LlmRequest request) {
        requireKey();
        OpenAiChatOptions options = OpenAiChatOptions.builder()
                .model(props.chatModel())
                .temperature(props.temperature())
                // Native structured output: the API itself constrains the answer to our schema.
                .responseFormat(ResponseFormat.builder()
                        .type(ResponseFormat.Type.JSON_SCHEMA)
                        .jsonSchema(ResponseFormat.JsonSchema.builder()
                                .name(request.schemaName())
                                .schema(request.jsonSchema())
                                .strict(true)
                                .build())
                        .build())
                .build();
        Prompt prompt = new Prompt(List.of(
                new SystemMessage(request.systemPrompt()),
                new UserMessage(request.userPrompt())), options);
        try {
            ChatResponse response = chatModel.call(prompt);
            String text = response.getResult().getOutput().getText();
            Usage usage = response.getMetadata().getUsage();
            String model = response.getMetadata().getModel();
            return new LlmCompletion(text,
                    model == null || model.isBlank() ? props.chatModel() : model,
                    usage == null ? null : usage.getPromptTokens(),
                    usage == null ? null : usage.getCompletionTokens());
        } catch (NonTransientAiException | TransientAiException | ResourceAccessException e) {
            throw new LlmUnavailableException("The AI service rejected or couldn't take the request", e);
        }
    }

    @Override
    public float[] embed(String text) {
        requireKey();
        try {
            return embeddingModel.embed(text);
        } catch (NonTransientAiException | TransientAiException | ResourceAccessException e) {
            throw new LlmUnavailableException("The AI embedding service rejected or couldn't take the request", e);
        }
    }

    @Override
    public String embeddingModel() {
        return props.embeddingModel();
    }

    private void requireKey() {
        if (!props.apiKeyConfigured()) {
            throw new LlmUnavailableException("AI features need OPENAI_API_KEY to be set on the backend");
        }
    }
}
