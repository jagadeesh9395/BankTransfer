package com.jag.ai_intelligence_service.dto;

import jakarta.validation.constraints.NotBlank;

public record CopilotQueryRequest(
        @NotBlank(message = "Question cannot be empty")
        String question,
        String category
) {
}
