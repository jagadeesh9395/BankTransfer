package com.jag.ai_intelligence_service.controller;

import com.jag.ai_intelligence_service.client.AccountServiceFeignClient;
import com.jag.ai_intelligence_service.dto.AiChatRequest;
import com.jag.ai_intelligence_service.dto.AiChatResponse;
import com.jag.ai_intelligence_service.dto.AiContextResponse;
import com.jag.ai_intelligence_service.dto.AiContextResponse.ChatHistoryMessage;
import com.jag.ai_intelligence_service.dto.UserAccountContextDto;
import com.jag.ai_intelligence_service.service.LlmMetricsService;
import com.jag.ai_intelligence_service.service.PiiRedactionService;
import com.jag.ai_intelligence_service.tool.BankingChatTools;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/v1/ai")
public class BankingChatController {

    private static final String BANKING_SYSTEM_TEMPLATE = """
            You are a helpful banking assistant. The current logged-in customer is %s.
            Their account number is %s.
            You can answer questions about bank accounts, transactions, and balances.
            You can also help users with their bank account related queries and money transfers.
            When greeting the user, use their name: %s.
            Always be polite, accurate, and professional.
            
            Formatting guidelines:
            - All amounts in the database and tools are ALREADY in Indian Rupees (INR / ₹). NEVER convert, multiply, or alter any numeric amount—use the exact numbers returned by the tools with the ₹ symbol (e.g., **₹100.00**), and never use $ or USD.
            - Use clean GitHub-flavored Markdown so the chat UI can render it nicely.
            - Put each list item and each Markdown table row on its own line (never flatten tables onto a single line).
            - When showing transactions, present a clean Markdown table with columns like | Date | Type | Amount | Counterparty | Status |.
            - Highlight key amounts and account numbers in **bold**.
            /no_think
            """;

    private final ChatClient chatClient;
    private final ChatMemory chatMemory;
    private final BankingChatTools bankingChatTools;
    private final AccountServiceFeignClient accountServiceFeignClient;
    private final PiiRedactionService piiRedactionService;
    private final LlmMetricsService llmMetricsService;

    public BankingChatController(
            ChatClient.Builder chatClientBuilder,
            ChatMemory chatMemory,
            BankingChatTools bankingChatTools,
            AccountServiceFeignClient accountServiceFeignClient,
            PiiRedactionService piiRedactionService,
            LlmMetricsService llmMetricsService) {
        this.chatClient = chatClientBuilder
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(chatMemory).build())
                .build();
        this.chatMemory = chatMemory;
        this.bankingChatTools = bankingChatTools;
        this.accountServiceFeignClient = accountServiceFeignClient;
        this.piiRedactionService = piiRedactionService;
        this.llmMetricsService = llmMetricsService;
    }

    @GetMapping("/chat")
    public String chat(@RequestParam String message, @RequestParam(required = false) String username) {
        UserAccountContextDto ctx = resolveUserContext(username);
        return invokeChat(ctx, message);
    }

    @PostMapping("/chat")
    public ResponseEntity<AiChatResponse> chatSync(@Valid @RequestBody AiChatRequest request) {
        UserAccountContextDto ctx = resolveUserContext(request.username());
        String reply = invokeChat(ctx, request.message());

        UserAccountContextDto refreshed = resolveUserContext(ctx.username());
        Double latestBalance = refreshed.balance() != null ? refreshed.balance().doubleValue() : null;
        List<String> suggestions = buildSuggestedActions(request.message(), reply);

        return ResponseEntity.ok(new AiChatResponse(
                reply,
                refreshed.username(),
                refreshed.customerName(),
                refreshed.accountNumber(),
                latestBalance,
                suggestions,
                Instant.now()
        ));
    }

    @GetMapping("/context")
    public ResponseEntity<AiContextResponse> getContext(@RequestParam(required = false) String username) {
        UserAccountContextDto ctx = resolveUserContext(username);
        Double balance = ctx.balance() != null ? ctx.balance().doubleValue() : null;
        List<ChatHistoryMessage> history = extractChatHistory(ctx.username());

        return ResponseEntity.ok(new AiContextResponse(
                ctx.username(),
                ctx.customerName(),
                ctx.accountNumber(),
                balance,
                history
        ));
    }

    @DeleteMapping("/history")
    public ResponseEntity<Void> clearHistory(@RequestParam(required = false) String username) {
        UserAccountContextDto ctx = resolveUserContext(username);
        chatMemory.clear(ctx.username());
        return ResponseEntity.noContent().build();
    }

    private String invokeChat(UserAccountContextDto ctx, String rawMessage) {
        String sanitized = piiRedactionService.redact(rawMessage);
        String systemPrompt = String.format(
                BANKING_SYSTEM_TEMPLATE,
                ctx.customerName(),
                ctx.accountNumber(),
                ctx.customerName()
        );
        return llmMetricsService.recordLlmCall("banking_chat", () ->
                chatClient.prompt()
                        .system(systemPrompt)
                        .tools(bankingChatTools)
                        .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, ctx.username()))
                        .user(sanitized)
                        .call()
                        .content()
        );
    }

    private UserAccountContextDto resolveUserContext(String username) {
        String resolved = (username == null || username.isBlank()) ? "anonymous" : username.trim();
        try {
            UserAccountContextDto dto = accountServiceFeignClient.getUserContext(resolved);
            if (dto != null) {
                return dto;
            }
        } catch (Exception ex) {
            log.warn("Could not fetch user context for {}: {}", resolved, ex.getMessage());
        }
        return new UserAccountContextDto(resolved, "Guest", "N/A", null);
    }

    private List<ChatHistoryMessage> extractChatHistory(String username) {
        List<Message> stored = chatMemory.get(username);
        List<ChatHistoryMessage> history = new ArrayList<>();
        if (stored == null) {
            return history;
        }
        for (Message msg : stored) {
            if (msg instanceof UserMessage userMsg) {
                String text = userMsg.getText();
                if (text != null && !text.isBlank()) {
                    history.add(new ChatHistoryMessage("user", text));
                }
            } else if (msg instanceof AssistantMessage aiMsg) {
                String text = aiMsg.getText();
                if (text != null && !text.isBlank()) {
                    history.add(new ChatHistoryMessage("bot", text));
                }
            }
        }
        return history;
    }

    private List<String> buildSuggestedActions(String userMessage, String reply) {
        String lower = (userMessage + " " + reply).toLowerCase();
        if (lower.contains("transfer") && (lower.contains("success") || lower.contains("completed") || lower.contains("txn-"))) {
            return List.of("What is my account balance?", "Show my recent transactions", "Make another transfer");
        }
        if (lower.contains("balance")) {
            return List.of("Show my recent transactions", "Help me transfer money");
        }
        if (lower.contains("transaction")) {
            return List.of("What is my account balance?", "Help me transfer money");
        }
        return List.of("What is my account balance?", "Show my recent transactions", "Help me transfer money");
    }
}
