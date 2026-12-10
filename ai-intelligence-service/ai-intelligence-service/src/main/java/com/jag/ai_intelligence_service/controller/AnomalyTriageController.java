package com.jag.ai_intelligence_service.controller;

import com.jag.ai_intelligence_service.consumer.TransactionAnomalyConsumer;
import com.jag.ai_intelligence_service.entity.RiskTriageRecord;
import com.jag.ai_intelligence_service.event.TransactionSettledEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/triage")
@RequiredArgsConstructor
public class AnomalyTriageController {

    private final TransactionAnomalyConsumer transactionAnomalyConsumer;
    private final MongoTemplate mongoTemplate;

    @PostMapping("/evaluate")
    public ResponseEntity<RiskTriageRecord> evaluate(@RequestBody TransactionSettledEvent event) {
        return ResponseEntity.ok(transactionAnomalyConsumer.triage(event));
    }

    @GetMapping("/assessments")
    public ResponseEntity<List<RiskTriageRecord>> getAssessments(
            @RequestParam(required = false) String accountNumber) {
        Query query = new Query().with(Sort.by(Sort.Direction.DESC, "triagedAt"));
        if (accountNumber != null && !accountNumber.isBlank()) {
            query.addCriteria(Criteria.where("sourceAccount").is(accountNumber));
        }
        return ResponseEntity.ok(mongoTemplate.find(query, RiskTriageRecord.class));
    }
}
