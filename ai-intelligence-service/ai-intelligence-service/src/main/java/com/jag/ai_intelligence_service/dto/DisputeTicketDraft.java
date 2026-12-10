package com.jag.ai_intelligence_service.dto;

import java.math.BigDecimal;
import java.util.List;

public record DisputeTicketDraft(
        String disputedTransactionReference,
        BigDecimal disputedAmount,
        String category,
        String investigationSummary,
        String policyReference,
        String recommendedAction,
        List<String> riskIndicators
) {
}
