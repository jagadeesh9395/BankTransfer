package com.jag.ai_intelligence_service.dto;

import jakarta.validation.constraints.NotBlank;

public record AiChatRequest(
        @NotBlank(message = "Message cannot be empty")
        String message,
        String username
) {
}
