package com.jag.ai_intelligence_service.dto;

import java.time.Instant;

public record CopilotQueryResponse(
        String answer,
        boolean grounded,
        String categoryFilter,
        Instant timestamp
) {
}
