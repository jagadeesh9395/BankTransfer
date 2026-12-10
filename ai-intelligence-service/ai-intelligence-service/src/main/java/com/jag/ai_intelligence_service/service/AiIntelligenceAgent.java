package com.jag.ai_intelligence_service.service;

import dev.langchain4j.service.MemoryId;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import dev.langchain4j.service.spring.AiService;

@AiService(chatMemoryProvider = "chatMemoryProvider")
public interface AiIntelligenceAgent {

    @SystemMessage(
            """
            You are the AI Intelligence Service for BankTransfer.
            Provide concise, accurate, and polite banking assistance.
            All amounts in the system are in Indian Rupees (INR / ₹). Never convert or alter numeric amounts.
            Format responses using clean GitHub-flavored Markdown.
            """
    )
    @UserMessage("{{message}}")
    String chat(@MemoryId String memoryId, @V("message") String message);
}
