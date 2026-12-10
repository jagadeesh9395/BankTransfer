package com.jag.ai_intelligence_service.consumer;

import com.jag.ai_intelligence_service.dto.AnomalyMetrics;
import com.jag.ai_intelligence_service.dto.RiskAssessment;
import com.jag.ai_intelligence_service.entity.RiskTriageRecord;
import com.jag.ai_intelligence_service.event.TransactionSettledEvent;
import com.jag.ai_intelligence_service.service.AnomalyDetectionService;
import com.jag.ai_intelligence_service.service.RiskTriageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Slf4j
@Component
@RequiredArgsConstructor
public class TransactionAnomalyConsumer {

    private final AnomalyDetectionService anomalyDetectionService;
    private final RiskTriageService riskTriageService;
    private final MongoTemplate mongoTemplate;

    @KafkaListener(
            topics = "${app.kafka.topics.transaction-settled:transaction-settled-events}",
            groupId = "${spring.kafka.consumer.group-id:ai-anomaly-triage-group}"
    )
    public void onTransactionSettled(TransactionSettledEvent event) {
        log.info("Consumed TransactionSettledEvent: ref={}, from={}, to={}, amount={}",
                event.transactionReference(), event.sourceAccount(), event.destinationAccount(), event.amount());
        triage(event);
    }

    public RiskTriageRecord triage(TransactionSettledEvent event) {
        AnomalyMetrics metrics = anomalyDetectionService.evaluateAndRecord(event);

        if (!metrics.flagged()) {
            log.info("Transaction {} cleared deterministic checks (no anomalies flagged). Skipping LLM call.",
                    event.transactionReference());
            return RiskTriageRecord.builder()
                    .transactionReference(event.transactionReference())
                    .sourceAccount(event.sourceAccount())
                    .destinationAccount(event.destinationAccount())
                    .amount(event.amount() != null ? event.amount().doubleValue() : 0.0)
                    .flagged(false)
                    .metrics(metrics)
                    .assessment(null)
                    .triagedAt(Instant.now())
                    .build();
        }

        log.warn("Anomaly flagged for ref={}: {}. Invoking RiskTriageService...",
                event.transactionReference(), metrics.reasons());

        RiskAssessment assessment = riskTriageService.assessRisk(event, metrics);

        RiskTriageRecord record = RiskTriageRecord.builder()
                .transactionReference(event.transactionReference())
                .sourceAccount(event.sourceAccount())
                .destinationAccount(event.destinationAccount())
                .amount(event.amount() != null ? event.amount().doubleValue() : 0.0)
                .flagged(true)
                .metrics(metrics)
                .assessment(assessment)
                .triagedAt(Instant.now())
                .build();

        mongoTemplate.save(record);
        log.info("Saved RiskAssessment for ref={}: score={}, category={}, requiresHold={}",
                event.transactionReference(), assessment.score(), assessment.category(), assessment.requiresHold());

        return record;
    }
}
