package com.jag.ai_intelligence_service.service;

import com.jag.ai_intelligence_service.dto.AnomalyMetrics;
import com.jag.ai_intelligence_service.entity.SettledTransactionDocument;
import com.jag.ai_intelligence_service.event.TransactionSettledEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bson.Document;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class AnomalyDetectionService {

    private static final String COLLECTION = "settled_transactions";

    private final MongoTemplate mongoTemplate;

    @Value("${app.triage.lookback-days:90}")
    private int lookbackDays;

    @Value("${app.triage.spend-multiplier:3.0}")
    private double spendMultiplier;

    @Value("${app.triage.velocity-1h-threshold:5}")
    private long velocity1hThreshold;

    @Value("${app.triage.new-payee-min-amount:5000.0}")
    private double newPayeeMinAmount;

    @Value("${app.triage.cold-start-high-amount:10000.0}")
    private double coldStartHighAmount;

    public AnomalyMetrics evaluateAndRecord(TransactionSettledEvent event) {
        Instant now = event.settledAt() != null ? event.settledAt() : Instant.now();
        Instant ninetyDaysAgo = now.minus(lookbackDays, ChronoUnit.DAYS);
        Instant oneHourAgo = now.minus(1, ChronoUnit.HOURS);

        // 1. 90-day average spend & transaction count via MongoDB Aggregation
        Aggregation avgSpendAgg = Aggregation.newAggregation(
                Aggregation.match(Criteria.where("sourceAccount").is(event.sourceAccount())
                        .and("settledAt").gte(ninetyDaysAgo).lte(now)),
                Aggregation.group("sourceAccount")
                        .avg("amount").as("avgSpend")
                        .count().as("txCount")
        );
        AggregationResults<Document> avgResults = mongoTemplate.aggregate(avgSpendAgg, COLLECTION, Document.class);
        Document avgDoc = avgResults.getUniqueMappedResult();

        double avg90DaySpend = avgDoc != null && avgDoc.get("avgSpend") != null
                ? ((Number) avgDoc.get("avgSpend")).doubleValue()
                : 0.0;
        long txCount90Days = avgDoc != null && avgDoc.get("txCount") != null
                ? ((Number) avgDoc.get("txCount")).longValue()
                : 0L;

        // 2. 1-hour velocity via MongoDB Aggregation
        Aggregation velocityAgg = Aggregation.newAggregation(
                Aggregation.match(Criteria.where("sourceAccount").is(event.sourceAccount())
                        .and("settledAt").gte(oneHourAgo).lte(now)),
                Aggregation.count().as("recentCount")
        );
        AggregationResults<Document> velResults = mongoTemplate.aggregate(velocityAgg, COLLECTION, Document.class);
        Document velDoc = velResults.getUniqueMappedResult();
        long velocity1Hour = velDoc != null && velDoc.get("recentCount") != null
                ? ((Number) velDoc.get("recentCount")).longValue()
                : 0L;

        // 3. New-payee check over 90 days via MongoDB Aggregation
        Aggregation payeeAgg = Aggregation.newAggregation(
                Aggregation.match(Criteria.where("sourceAccount").is(event.sourceAccount())
                        .and("destinationAccount").is(event.destinationAccount())
                        .and("settledAt").gte(ninetyDaysAgo).lte(now)),
                Aggregation.count().as("payeeCount")
        );
        AggregationResults<Document> payeeResults = mongoTemplate.aggregate(payeeAgg, COLLECTION, Document.class);
        Document payeeDoc = payeeResults.getUniqueMappedResult();
        long priorPayeeCount = payeeDoc != null && payeeDoc.get("payeeCount") != null
                ? ((Number) payeeDoc.get("payeeCount")).longValue()
                : 0L;
        boolean newPayee = priorPayeeCount == 0L;

        // 4. Deterministic anomaly rules
        double txAmount = event.amount() != null ? event.amount().doubleValue() : 0.0;
        boolean highAmountSpike = txCount90Days > 0
                ? txAmount > (avg90DaySpend * spendMultiplier)
                : txAmount >= coldStartHighAmount;
        boolean velocitySpike = (velocity1Hour + 1) >= velocity1hThreshold;
        boolean newPayeeHighValue = newPayee && txAmount >= newPayeeMinAmount;

        List<String> reasons = new ArrayList<>();
        if (highAmountSpike) {
            reasons.add(txCount90Days > 0
                    ? String.format("Amount ₹%.2f exceeds %.1fx 90-day avg (₹%.2f)", txAmount, spendMultiplier, avg90DaySpend)
                    : String.format("Cold-start high-value transfer ₹%.2f (>= ₹%.2f)", txAmount, coldStartHighAmount));
        }
        if (velocitySpike) {
            reasons.add(String.format("High velocity: %d transfers in last 1 hour (threshold %d)", velocity1Hour + 1, velocity1hThreshold));
        }
        if (newPayeeHighValue) {
            reasons.add(String.format("New payee %s with amount ₹%.2f (>= ₹%.2f)", event.destinationAccount(), txAmount, newPayeeMinAmount));
        }

        boolean flagged = !reasons.isEmpty();

        log.info("Anomaly evaluation for ref={}: amount=₹{}, avg90DaySpend=₹{}, txCount90Days={}, velocity1h={}, newPayee={}, flagged={}",
                event.transactionReference(), String.format("%.2f", txAmount), String.format("%.2f", avg90DaySpend),
                txCount90Days, velocity1Hour + 1, newPayee, flagged);

        // 5. Persist current settled transaction for future 90-day aggregations
        SettledTransactionDocument doc = SettledTransactionDocument.builder()
                .transactionReference(event.transactionReference())
                .sourceAccount(event.sourceAccount())
                .destinationAccount(event.destinationAccount())
                .amount(txAmount)
                .transactionType(event.transactionType())
                .status(event.status())
                .settledAt(now)
                .build();
        mongoTemplate.save(doc);

        return new AnomalyMetrics(
                avg90DaySpend,
                txCount90Days,
                velocity1Hour + 1,
                newPayee,
                highAmountSpike,
                velocitySpike,
                newPayeeHighValue,
                flagged,
                reasons
        );
    }
}
