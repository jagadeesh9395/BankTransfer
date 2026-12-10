package com.jag.ai_intelligence_service.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record AccountProfileDto(
        String accountNumber,
        String customerId,
        String customerName,
        String email,
        Boolean kycVerified,
        BigDecimal balance,
        String status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
