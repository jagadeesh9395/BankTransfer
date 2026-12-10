package com.jag.ai_intelligence_service.dto;

import jakarta.validation.constraints.NotBlank;

public record DisputeSubmitRequest(
        @NotBlank(message = "Account number is required")
        String accountNumber,
        @NotBlank(message = "Dispute description is required")
        String description
) {
}
