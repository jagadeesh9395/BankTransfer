package com.jag.account_service.dto;

import com.jag.account_service.entity.sql.AccountStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record AccountProfileResponse(
        String accountNumber,
        String customerId,
        String customerName,
        String email,
        Boolean kycVerified,
        BigDecimal balance,
        AccountStatus status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
