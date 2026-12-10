package com.jag.ai_intelligence_service.dto;

import java.math.BigDecimal;

public record TransferRequestDto(
        String fromAccountNumber,
        String toAccountNumber,
        BigDecimal amount,
        String performedBy
) {
}
