package com.jag.ai_intelligence_service.dto;

import java.util.List;

public record AnomalyMetrics(
        double avg90DaySpend,
        long txCount90Days,
        long velocity1Hour,
        boolean newPayee,
        boolean highAmountSpike,
        boolean velocitySpike,
        boolean newPayeeHighValue,
        boolean flagged,
        List<String> reasons
) {
}
