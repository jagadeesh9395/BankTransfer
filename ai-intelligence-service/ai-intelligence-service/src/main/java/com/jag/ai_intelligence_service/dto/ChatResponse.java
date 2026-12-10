package com.jag.ai_intelligence_service.dto;

import java.time.Instant;

public record ChatResponse(
        String reply,
        String username,
        String provider,
        String model,
        boolean virtualThread,
        Instant timestamp
) {
}
