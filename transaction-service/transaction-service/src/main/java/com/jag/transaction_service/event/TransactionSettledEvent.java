package com.jag.transaction_service.event;

import java.math.BigDecimal;
import java.time.Instant;

public record TransactionSettledEvent(
        String transactionReference,
        String sourceAccount,
        String destinationAccount,
        BigDecimal amount,
        String transactionType,
        String status,
        Instant settledAt
) {
}
