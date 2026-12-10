package com.jag.ai_intelligence_service.dto;

import java.util.List;

public record AiContextResponse(
        String username,
        String customerName,
        String accountNumber,
        Double balance,
        List<ChatHistoryMessage> history
) {
    public record ChatHistoryMessage(String sender, String text) {
    }
}
