package com.jag.ai_intelligence_service.dto;

import java.time.Instant;
import java.util.List;

public record AiChatResponse(
        String reply,
        String username,
        String customerName,
        String accountNumber,
        Double balance,
        List<String> suggestedActions,
        Instant timestamp
) {
}
