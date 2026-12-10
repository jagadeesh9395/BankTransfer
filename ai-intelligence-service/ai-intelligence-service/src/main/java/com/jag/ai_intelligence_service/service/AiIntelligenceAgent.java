package com.jag.ai_intelligence_service.service;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.stereotype.Service;

@Service
public class AiIntelligenceAgent {

    private static final String SYSTEM_PROMPT = """
            You are the AI Intelligence Service for BankTransfer.
            Provide concise, accurate, and polite banking assistance.
            All amounts in the system are in Indian Rupees (INR / ₹). Never convert or alter numeric amounts.
            Format responses using clean GitHub-flavored Markdown.
            /no_think
            """;

    private final ChatClient chatClient;

    public AiIntelligenceAgent(ChatClient.Builder chatClientBuilder, ChatMemory chatMemory) {
        this.chatClient = chatClientBuilder
                .defaultSystem(SYSTEM_PROMPT)
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(chatMemory).build())
                .build();
    }

    public String chat(String memoryId, String message) {
        return chatClient.prompt()
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, memoryId))
                .user(message)
                .call()
                .content();
    }
}
