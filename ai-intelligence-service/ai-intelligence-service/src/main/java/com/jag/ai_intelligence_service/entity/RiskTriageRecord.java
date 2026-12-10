package com.jag.ai_intelligence_service.entity;

import com.jag.ai_intelligence_service.dto.AnomalyMetrics;
import com.jag.ai_intelligence_service.dto.RiskAssessment;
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
@Document(collection = "risk_assessments")
public class RiskTriageRecord {

    @Id
    private String id;

    @Indexed(unique = true)
    private String transactionReference;

    @Indexed
    private String sourceAccount;

    private String destinationAccount;

    private double amount;

    private boolean flagged;

    private AnomalyMetrics metrics;

    private RiskAssessment assessment;

    private Instant triagedAt;
}
