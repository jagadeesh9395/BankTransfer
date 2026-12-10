package com.jag.ai_intelligence_service.dto;

import java.time.Instant;
import java.util.Map;

public record DeviceHistoryDto(
        String id,
        String accountNumber,
        String action,
        String performedBy,
        Instant timestamp,
        Map<String, Object> metadata
) {
}
