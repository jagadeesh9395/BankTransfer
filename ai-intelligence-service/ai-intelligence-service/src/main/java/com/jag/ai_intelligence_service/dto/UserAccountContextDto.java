package com.jag.ai_intelligence_service.dto;

import java.math.BigDecimal;

public record UserAccountContextDto(
        String username,
        String customerName,
        String accountNumber,
        BigDecimal balance
) {
}
