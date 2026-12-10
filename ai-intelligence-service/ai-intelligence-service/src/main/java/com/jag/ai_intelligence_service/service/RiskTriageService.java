package com.jag.ai_intelligence_service.service;

import com.jag.ai_intelligence_service.dto.AnomalyMetrics;
import com.jag.ai_intelligence_service.dto.RiskAssessment;
import com.jag.ai_intelligence_service.event.TransactionSettledEvent;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class RiskTriageService {

    private final RiskAssessmentAgent riskAssessmentAgent;
    private final LlmMetricsService llmMetricsService;

    @CircuitBreaker(name = "llmCircuitBreaker", fallbackMethod = "fallbackAssessRisk")
    public RiskAssessment assessRisk(TransactionSettledEvent event, AnomalyMetrics metrics) {
        return llmMetricsService.recordLlmCall("anomaly_triage", () -> riskAssessmentAgent.assessRisk(
                event.transactionReference(),
                event.sourceAccount(),
                event.destinationAccount(),
                String.format("%.2f", event.amount() != null ? event.amount().doubleValue() : 0.0),
                String.format("%.2f", metrics.avg90DaySpend()),
                metrics.txCount90Days(),
                metrics.velocity1Hour(),
                metrics.newPayee(),
                String.join("; ", metrics.reasons())
        ));
    }

    public RiskAssessment fallbackAssessRisk(TransactionSettledEvent event, AnomalyMetrics metrics, Throwable cause) {
        log.warn("LLM circuit breaker fallback triggered for ref={}: {}",
                event.transactionReference(), cause.getMessage());
        llmMetricsService.recordFallback("anomaly_triage");

        int score = 40;
        if (metrics.highAmountSpike()) score += 30;
        if (metrics.velocitySpike()) score += 25;
        if (metrics.newPayeeHighValue()) score += 20;
        score = Math.min(score, 100);

        int flagsCount = (metrics.highAmountSpike() ? 1 : 0)
                + (metrics.velocitySpike() ? 1 : 0)
                + (metrics.newPayeeHighValue() ? 1 : 0);

        String category;
        if (flagsCount > 1) {
            category = "COMPOUND_ANOMALY";
        } else if (metrics.highAmountSpike()) {
            category = "AMOUNT_SPIKE";
        } else if (metrics.velocitySpike()) {
            category = "VELOCITY_ABUSE";
        } else {
            category = "NEW_PAYEE_RISK";
        }

        boolean requiresHold = score >= 75;
        String reasoning = "[RULE_BASED_FALLBACK] " + String.join("; ", metrics.reasons());

        return new RiskAssessment(score, category, reasoning, requiresHold);
    }
}
