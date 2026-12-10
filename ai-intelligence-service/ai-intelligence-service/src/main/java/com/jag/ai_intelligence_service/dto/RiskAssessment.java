package com.jag.ai_intelligence_service.dto;

import dev.langchain4j.model.output.structured.Description;

public record RiskAssessment(
        @Description("Risk score from 0 (safe) to 100 (critical fraud risk)")
        int score,
        @Description("Risk category such as AMOUNT_SPIKE, VELOCITY_ABUSE, NEW_PAYEE_RISK, or COMPOUND_ANOMALY")
        String category,
        @Description("Concise explanation of why this flagged transaction poses this risk level")
        String reasoning,
        @Description("True if the account/transaction should be placed on temporary compliance hold")
        boolean requiresHold
) {
}
