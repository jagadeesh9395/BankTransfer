package com.jag.account_service.dto;

import java.math.BigDecimal;

public record UserAccountContextResponse(
        String username,
        String customerName,
        String accountNumber,
        BigDecimal balance
) {
}
