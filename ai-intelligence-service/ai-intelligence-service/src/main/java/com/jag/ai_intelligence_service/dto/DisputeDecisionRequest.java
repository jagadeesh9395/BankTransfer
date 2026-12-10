package com.jag.ai_intelligence_service.dto;

public record DisputeDecisionRequest(
        boolean approved,
        String reviewerNotes
) {
}
