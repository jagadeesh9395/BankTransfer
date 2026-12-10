package com.jag.ai_intelligence_service.dto;

public record RiskAssessment(
        int score,
        String category,
        String reasoning,
        boolean requiresHold
) {
}
