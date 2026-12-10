package com.jag.ai_intelligence_service.service;

import com.jag.ai_intelligence_service.dto.AccountProfileDto;
import com.jag.ai_intelligence_service.dto.DisputeTicketDraft;
import com.jag.ai_intelligence_service.dto.TransactionDto;
import com.jag.ai_intelligence_service.entity.DisputeResolutionTicket;
import com.jag.ai_intelligence_service.tool.DisputeDiagnosticTools;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
public class DisputeResolutionService {

    private static final Pattern AMOUNT_PATTERN = Pattern.compile("(?:₹|INR\\s*)?(\\d[\\d,]*(?:\\.\\d{1,2})?)");

    private static final String DISPUTE_AGENT_SYSTEM_PROMPT = """
            You are an autonomous Banking Dispute Resolution Agent.
            When a customer submits a natural-language dispute, you MUST:
            1. Call getAccountProfile(accountNumber) to inspect customer KYC, account status, and balance.
            2. Call getRecentTransactions(accountNumber) to locate the matching disputed transaction (by amount, time, or counterparty).
            3. Call checkDeviceHistory(accountNumber) to inspect recent session/audit activity around the transaction.
            4. Call lookupDisputePolicy(query) to cross-reference the bank's RAG dispute resolution policy rules.
            5. Return a complete DisputeTicketDraft with non-empty fields:
               - disputedTransactionReference: exact TXN reference from getRecentTransactions, or "UNMATCHED"
               - disputedAmount: numeric amount in INR
               - category: UNAUTHORIZED_TRANSFER or AMOUNT_DISCREPANCY or DUPLICATE_DEBIT
               - investigationSummary: 2-3 sentence summary of findings across account, transactions, device history, and policy
               - policyReference: cited policy source/rule or "STANDARD_DISPUTE_REVIEW"
               - recommendedAction: one of PROVISIONAL_CREDIT_AND_HOLD, ESCALATE_TO_FRAUD_OPS, REQUEST_CUSTOMER_VERIFICATION, REJECT_INSUFFICIENT_EVIDENCE
               - riskIndicators: list of short indicator tags
            /no_think
            """;

    private final ChatClient chatClient;
    private final DisputeDiagnosticTools diagnosticTools;
    private final MongoTemplate mongoTemplate;
    private final PiiRedactionService piiRedactionService;
    private final LlmMetricsService llmMetricsService;

    public DisputeResolutionService(
            ChatClient.Builder chatClientBuilder,
            DisputeDiagnosticTools diagnosticTools,
            MongoTemplate mongoTemplate,
            PiiRedactionService piiRedactionService,
            LlmMetricsService llmMetricsService) {
        this.chatClient = chatClientBuilder
                .defaultSystem(DISPUTE_AGENT_SYSTEM_PROMPT)
                .build();
        this.diagnosticTools = diagnosticTools;
        this.mongoTemplate = mongoTemplate;
        this.piiRedactionService = piiRedactionService;
        this.llmMetricsService = llmMetricsService;
    }

    @CircuitBreaker(name = "llmCircuitBreaker", fallbackMethod = "fallbackSubmitDispute")
    public DisputeResolutionTicket submitDispute(String accountNumber, String description) {
        log.info("Starting autonomous dispute investigation for accountNumber={}", accountNumber);
        String sanitizedDescription = piiRedactionService.redact(description);

        String userPrompt = String.format(
                "Account Number: %s\nCustomer Dispute Claim: %s\n\nInvestigate using all diagnostic and policy tools, then return the populated DisputeTicketDraft.",
                accountNumber, sanitizedDescription
        );

        DisputeTicketDraft draft = null;
        try {
            draft = llmMetricsService.recordLlmCall("dispute_agent", () ->
                    chatClient.prompt()
                            .tools(diagnosticTools)
                            .user(userPrompt)
                            .call()
                            .entity(DisputeTicketDraft.class)
            );
        } catch (Exception ex) {
            log.warn("Structured entity parsing failed for dispute_agent, falling back to deterministic enrichment: {}",
                    ex.getMessage());
        }

        return buildAndSaveEnrichedTicket(accountNumber, sanitizedDescription, draft, false);
    }

    public DisputeResolutionTicket fallbackSubmitDispute(String accountNumber, String description, Throwable cause) {
        log.warn("Dispute agent circuit breaker fallback triggered for accountNumber={}: {}",
                accountNumber, cause.getMessage());
        llmMetricsService.recordFallback("dispute_agent");
        return buildAndSaveEnrichedTicket(accountNumber, piiRedactionService.redact(description), null, true);
    }

    private DisputeResolutionTicket buildAndSaveEnrichedTicket(
            String accountNumber,
            String sanitizedDescription,
            DisputeTicketDraft draft,
            boolean isFallback) {

        TransactionDto matchedTx = findMatchingTransaction(accountNumber, sanitizedDescription);
        AccountProfileDto profile = fetchProfileSafe(accountNumber);
        String policySnippet = fetchPolicySafe(sanitizedDescription);

        String txRef = hasText(draft != null ? draft.disputedTransactionReference() : null)
                && !"UNMATCHED".equalsIgnoreCase(draft.disputedTransactionReference())
                ? draft.disputedTransactionReference()
                : (matchedTx != null ? matchedTx.transactionReference() : "UNMATCHED");

        BigDecimal amount = (draft != null && draft.disputedAmount() != null)
                ? draft.disputedAmount()
                : (matchedTx != null ? matchedTx.amount() : extractFirstAmount(sanitizedDescription));

        String lowerClaim = sanitizedDescription.toLowerCase();
        boolean isWrongAmount = lowerClaim.contains("wrong amount") || lowerClaim.contains("entered") || lowerClaim.contains("typo");

        String category = hasText(draft != null ? draft.category() : null)
                ? draft.category()
                : (isWrongAmount ? "AMOUNT_DISCREPANCY" : "UNAUTHORIZED_TRANSFER");

        String recommendedAction = hasText(draft != null ? draft.recommendedAction() : null)
                ? draft.recommendedAction()
                : (isFallback ? "ESCALATE_TO_FRAUD_OPS"
                : (isWrongAmount ? "REQUEST_CUSTOMER_VERIFICATION" : "PROVISIONAL_CREDIT_AND_HOLD"));

        String policyRef = hasText(draft != null ? draft.policyReference() : null)
                ? draft.policyReference()
                : (!"NO_DISPUTE_POLICY_CHUNKS_FOUND".equals(policySnippet)
                ? "RAG_DISPUTE_POLICY_MATCHED"
                : "STANDARD_DISPUTE_REVIEW_POLICY");

        List<String> indicators = (draft != null && draft.riskIndicators() != null && !draft.riskIndicators().isEmpty())
                ? new ArrayList<>(draft.riskIndicators())
                : new ArrayList<>();
        if (matchedTx != null && indicators.stream().noneMatch(s -> s.contains("MATCHED"))) {
            indicators.add("MATCHED_LEDGER_TXN:" + matchedTx.transactionReference());
        }
        if (profile != null && Boolean.TRUE.equals(profile.kycVerified())) {
            indicators.add("KYC_VERIFIED");
        }
        if (isWrongAmount) {
            indicators.add("AMOUNT_DISCREPANCY_CLAIM");
        }
        if (isFallback) {
            indicators.add("LLM_CIRCUIT_BREAKER_FALLBACK");
        }

        String summary = hasText(draft != null ? draft.investigationSummary() : null)
                ? draft.investigationSummary()
                : buildDefaultSummary(accountNumber, matchedTx, profile, isWrongAmount, isFallback);

        String ticketId = "DSP-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        DisputeResolutionTicket ticket = DisputeResolutionTicket.builder()
                .ticketId(ticketId)
                .accountNumber(accountNumber)
                .customerClaim(sanitizedDescription)
                .disputedTransactionReference(txRef)
                .disputedAmount(amount)
                .category(category)
                .investigationSummary(summary)
                .policyReference(policyRef)
                .recommendedAction(recommendedAction)
                .riskIndicators(indicators)
                .approvalStatus("PENDING_HUMAN_APPROVAL")
                .createdAt(Instant.now())
                .build();

        mongoTemplate.save(ticket);
        log.info("Drafted DisputeResolutionTicket ticketId={} for accountNumber={} (txRef={}, amount={}, action={})",
                ticketId, accountNumber, txRef, amount, recommendedAction);
        return ticket;
    }

    private TransactionDto findMatchingTransaction(String accountNumber, String claim) {
        try {
            List<TransactionDto> txs = diagnosticTools.getRecentTransactions(accountNumber);
            if (txs == null || txs.isEmpty()) return null;

            BigDecimal claimedAmount = extractFirstAmount(claim);
            for (TransactionDto tx : txs) {
                if (tx.transactionReference() != null && claim.contains(tx.transactionReference())) {
                    return tx;
                }
                if (claimedAmount != null && tx.amount() != null
                        && tx.amount().compareTo(claimedAmount) == 0) {
                    return tx;
                }
            }
            return txs.get(0);
        } catch (Exception ex) {
            log.warn("Could not match transaction for {}: {}", accountNumber, ex.getMessage());
            return null;
        }
    }

    private AccountProfileDto fetchProfileSafe(String accountNumber) {
        try {
            return diagnosticTools.getAccountProfile(accountNumber);
        } catch (Exception ex) {
            return null;
        }
    }

    private String fetchPolicySafe(String claim) {
        try {
            return diagnosticTools.lookupDisputePolicy(claim);
        } catch (Exception ex) {
            return "NO_DISPUTE_POLICY_CHUNKS_FOUND";
        }
    }

    private BigDecimal extractFirstAmount(String text) {
        if (text == null) return null;
        Matcher m = AMOUNT_PATTERN.matcher(text);
        while (m.find()) {
            String raw = m.group(1).replace(",", "");
            try {
                BigDecimal val = new BigDecimal(raw);
                if (val.compareTo(BigDecimal.valueOf(100)) >= 0) {
                    return val;
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return null;
    }

    private String buildDefaultSummary(
            String accountNumber,
            TransactionDto tx,
            AccountProfileDto profile,
            boolean isWrongAmount,
            boolean isFallback) {
        StringBuilder sb = new StringBuilder();
        if (isFallback) sb.append("[RULE_BASED_FALLBACK] ");
        sb.append("Account ").append(accountNumber);
        if (profile != null) {
            sb.append(" (Customer: ").append(profile.customerName())
              .append(", KYC: ").append(Boolean.TRUE.equals(profile.kycVerified()) ? "Verified" : "Pending")
              .append(", Balance: ₹").append(profile.balance()).append(")");
        }
        if (tx != null) {
            sb.append(". Matched transaction ").append(tx.transactionReference())
              .append(" for ₹").append(tx.amount())
              .append(" to ").append(tx.destinationAccount())
              .append(" (Status: ").append(tx.status()).append(")");
        }
        sb.append(isWrongAmount
                ? ". Customer reported an incorrect transfer amount entry; recommended verification and beneficiary reversal request."
                : ". Flagged for compliance review under bank dispute rules.");
        return sb.toString();
    }

    private boolean hasText(String s) {
        return s != null && !s.isBlank();
    }

    public List<DisputeResolutionTicket> listTickets(String accountNumber) {
        Query query = new Query().with(Sort.by(Sort.Direction.DESC, "createdAt"));
        if (accountNumber != null && !accountNumber.isBlank()) {
            query.addCriteria(Criteria.where("accountNumber").is(accountNumber));
        }
        return mongoTemplate.find(query, DisputeResolutionTicket.class);
    }

    public DisputeResolutionTicket decideTicket(String ticketId, boolean approved, String reviewerNotes) {
        Query query = Query.query(Criteria.where("ticketId").is(ticketId));
        DisputeResolutionTicket ticket = mongoTemplate.findOne(query, DisputeResolutionTicket.class);
        if (ticket == null) {
            throw new IllegalArgumentException("Dispute ticket not found: " + ticketId);
        }
        ticket.setApprovalStatus(approved ? "APPROVED" : "REJECTED");
        ticket.setReviewerNotes(reviewerNotes);
        ticket.setReviewedAt(Instant.now());
        mongoTemplate.save(ticket);
        return ticket;
    }
}
