package com.jag.ai_intelligence_service.dto;

import java.time.Instant;

public record IngestResponse(
        String source,
        String category,
        String effectiveDate,
        int chunksStored,
        Instant ingestedAt
) {
}
