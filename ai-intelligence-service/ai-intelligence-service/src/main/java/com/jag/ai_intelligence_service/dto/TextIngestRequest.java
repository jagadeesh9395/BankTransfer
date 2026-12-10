package com.jag.ai_intelligence_service.dto;

import jakarta.validation.constraints.NotBlank;

public record TextIngestRequest(
        @NotBlank(message = "Title is required")
        String title,
        @NotBlank(message = "Content is required")
        String content,
        @NotBlank(message = "Category is required (e.g., POLICY, FEE_SCHEDULE, DISPUTE_RULES)")
        String category,
        @NotBlank(message = "Effective date is required (e.g., 2026-01-01)")
        String effectiveDate
) {
}
