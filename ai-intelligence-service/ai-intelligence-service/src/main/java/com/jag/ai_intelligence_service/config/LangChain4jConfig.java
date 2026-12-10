package com.jag.ai_intelligence_service.config;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class LangChain4jConfig {

    @Bean("langchain4jChatModel")
    public ChatModel langchain4jChatModel(
            @Value("${langchain4j.open-ai.chat-model.base-url:http://192.168.50.1:11434/v1}") String baseUrl,
            @Value("${langchain4j.open-ai.chat-model.api-key:dummy}") String apiKey,
            @Value("${langchain4j.open-ai.chat-model.model-name:qwen3.5:4b}") String modelName,
            @Value("${langchain4j.open-ai.chat-model.temperature:0.4}") Double temperature,
            @Value("${langchain4j.open-ai.chat-model.log-requests:true}") Boolean logRequests,
            @Value("${langchain4j.open-ai.chat-model.log-responses:true}") Boolean logResponses) {
        return OpenAiChatModel.builder()
                .baseUrl(baseUrl)
                .apiKey(apiKey)
                .modelName(modelName)
                .temperature(temperature)
                .logRequests(logRequests)
                .logResponses(logResponses)
                .build();
    }
}
