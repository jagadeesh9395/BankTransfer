package com.jag.ai_intelligence_service.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "settled_transactions")
public class SettledTransactionDocument {

    @Id
    private String id;

    @Indexed(unique = true)
    private String transactionReference;

    @Indexed
    private String sourceAccount;

    @Indexed
    private String destinationAccount;

    private double amount;

    private String transactionType;

    private String status;

    @Indexed
    private Instant settledAt;
}
