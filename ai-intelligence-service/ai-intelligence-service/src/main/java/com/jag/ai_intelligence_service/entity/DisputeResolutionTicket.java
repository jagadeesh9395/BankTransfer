package com.jag.ai_intelligence_service.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "dispute_tickets")
public class DisputeResolutionTicket {

    @Id
    private String id;

    @Indexed(unique = true)
    private String ticketId;

    @Indexed
    private String accountNumber;

    private String customerClaim;

    private String disputedTransactionReference;

    private BigDecimal disputedAmount;

    private String category;

    private String investigationSummary;

    private String policyReference;

    private String recommendedAction;

    private List<String> riskIndicators;

    private String approvalStatus; // PENDING_HUMAN_APPROVAL, APPROVED, REJECTED

    private String reviewerNotes;

    private Instant createdAt;

    private Instant reviewedAt;
}
