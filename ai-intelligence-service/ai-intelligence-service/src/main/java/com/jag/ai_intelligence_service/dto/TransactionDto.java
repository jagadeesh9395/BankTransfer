package com.jag.ai_intelligence_service.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record TransactionDto(
        String transactionReference,
        String sourceAccount,
        String destinationAccount,
        BigDecimal amount,
        String status,
        LocalDateTime timestamp
) {
}
