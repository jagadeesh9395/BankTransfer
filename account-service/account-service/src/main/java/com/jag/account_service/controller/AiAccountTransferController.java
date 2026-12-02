package com.jag.account_service.controller;

import com.jag.account_service.dto.AiChatRequest;
import com.jag.account_service.dto.AiChatResponse;
import com.jag.account_service.dto.AiContextResponse;
import com.jag.account_service.dto.AiContextResponse.ChatHistoryMessage;
import com.jag.account_service.service.AccountTransferService;
import com.jag.account_service.service.AiAccountServiceAgent;
import com.jag.account_service.util.AccountCustomerUtil;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.store.memory.chat.ChatMemoryStore;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/v1/ai")
@RequiredArgsConstructor
public class AiAccountTransferController {

    private final AiAccountServiceAgent aiAccountServiceAgent;
    private final AccountCustomerUtil accountCustomerUtil;
    private final AccountTransferService accountTransferService;
    private final ChatMemoryStore chatMemoryStore;

    @GetMapping("/chat")
    public String chat(@RequestParam String message, @RequestParam(required = false) String username) {
        UserContext ctx = resolveUserContext(username);
        return aiAccountServiceAgent.chat(ctx.username(), ctx.customerName(), ctx.accountNumber(), message);
    }

    @PostMapping("/chat")
    public ResponseEntity<AiChatResponse> chatSync(@Valid @RequestBody AiChatRequest request) {
        UserContext ctx = resolveUserContext(request.username());
        String reply = aiAccountServiceAgent.chat(ctx.username(), ctx.customerName(), ctx.accountNumber(), request.message());
        Double latestBalance = fetchBalanceSafe(ctx.accountNumber());
        List<String> suggestions = buildSuggestedActions(request.message(), reply);

        return ResponseEntity.ok(new AiChatResponse(
                reply,
                ctx.username(),
                ctx.customerName(),
                ctx.accountNumber(),
                latestBalance,
                suggestions,
                Instant.now()
        ));
    }

    @GetMapping("/context")
    public ResponseEntity<AiContextResponse> getContext(@RequestParam(required = false) String username) {
        UserContext ctx = resolveUserContext(username);
        Double balance = fetchBalanceSafe(ctx.accountNumber());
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
        UserContext ctx = resolveUserContext(username);
        chatMemoryStore.deleteMessages(ctx.username());
        return ResponseEntity.noContent().build();
    }

    private UserContext resolveUserContext(String requestedUsername) {
        String username = requestedUsername;
        if (username == null || username.isBlank()) {
            username = accountCustomerUtil.getAuthenticatedUsername();
        }
        if (username == null || username.isBlank() || "anonymousUser".equals(username)) {
            username = "anonymous";
        }

        String customerName = accountCustomerUtil.getCustomerNameByUsername(username);
        String accountNumber = accountCustomerUtil.getAccountNumberByUsername(username);

        if (customerName == null || customerName.isBlank()) {
            customerName = "Guest";
        }
        if (accountNumber == null || accountNumber.isBlank()) {
            accountNumber = "N/A";
        }
        return new UserContext(username, customerName, accountNumber);
    }

    private Double fetchBalanceSafe(String accountNumber) {
        if (accountNumber == null || "N/A".equals(accountNumber)) {
            return null;
        }
        try {
            return accountTransferService.getAccountBalanceByAccountNumber(accountNumber);
        } catch (Exception e) {
            return null;
        }
    }

    private List<ChatHistoryMessage> extractChatHistory(String username) {
        List<ChatMessage> stored = chatMemoryStore.getMessages(username);
        List<ChatHistoryMessage> history = new ArrayList<>();
        if (stored == null) {
            return history;
        }
        for (ChatMessage msg : stored) {
            if (msg instanceof UserMessage userMsg) {
                String text = userMsg.singleText();
                if (text != null && !text.isBlank()) {
                    history.add(new ChatHistoryMessage("user", text));
                }
            } else if (msg instanceof AiMessage aiMsg) {
                String text = aiMsg.text();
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

    private record UserContext(String username, String customerName, String accountNumber) {
    }
}
