package com.jag.ai_intelligence_service.tool;

import com.jag.ai_intelligence_service.client.AccountServiceFeignClient;
import com.jag.ai_intelligence_service.client.TransactionServiceFeignClient;
import com.jag.ai_intelligence_service.dto.AccountProfileDto;
import com.jag.ai_intelligence_service.dto.DeviceHistoryDto;
import com.jag.ai_intelligence_service.dto.TransactionDto;
import com.jag.ai_intelligence_service.service.PiiRedactionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Component
@RequiredArgsConstructor
public class DisputeDiagnosticTools {

    private final AccountServiceFeignClient accountServiceFeignClient;
    private final TransactionServiceFeignClient transactionServiceFeignClient;
    private final VectorStore vectorStore;
    private final PiiRedactionService piiRedactionService;

    @Tool(description = "Read-only diagnostic tool: fetch account profile, customer name, KYC status, balance, and account status for a given account number")
    public AccountProfileDto getAccountProfile(
            @ToolParam(description = "The bank account number, e.g. ACC001") String accountNumber) {
        log.info("@Tool getAccountProfile invoked for accountNumber={}", accountNumber);
        AccountProfileDto profile = accountServiceFeignClient.getAccountProfile(accountNumber);
        if (profile == null) {
            return null;
        }
        return new AccountProfileDto(
                profile.accountNumber(),
                profile.customerId(),
                profile.customerName(),
                piiRedactionService.redact(profile.email()),
                profile.kycVerified(),
                profile.balance(),
                profile.status(),
                profile.createdAt(),
                profile.updatedAt()
        );
    }

    @Tool(description = "Read-only diagnostic tool: fetch recent transactions for an account number including amounts, timestamps, counterparties, and references")
    public List<TransactionDto> getRecentTransactions(
            @ToolParam(description = "The bank account number, e.g. ACC001") String accountNumber) {
        log.info("@Tool getRecentTransactions invoked for accountNumber={}", accountNumber);
        List<TransactionDto> txs = transactionServiceFeignClient.getTransactionsByAccount(accountNumber);
        return txs != null && txs.size() > 15 ? txs.subList(0, 15) : txs;
    }

    @Tool(description = "Read-only diagnostic tool: check device, session, and account audit history to identify unusual login or transfer origins")
    public List<DeviceHistoryDto> checkDeviceHistory(
            @ToolParam(description = "The bank account number, e.g. ACC001") String accountNumber) {
        log.info("@Tool checkDeviceHistory invoked for accountNumber={}", accountNumber);
        List<DeviceHistoryDto> history = accountServiceFeignClient.getDeviceHistory(accountNumber);
        return history != null && history.size() > 15 ? history.subList(0, 15) : history;
    }

    @Tool(description = "Read-only policy tool: retrieve bank dispute resolution policy rules and eligibility criteria from the compliance RAG store")
    public String lookupDisputePolicy(
            @ToolParam(description = "Natural language query about dispute rules, unauthorized transfers, or provisional credit") String policyQuery) {
        log.info("@Tool lookupDisputePolicy invoked for query={}", policyQuery);
        List<Document> docs = vectorStore.similaritySearch(
                SearchRequest.builder()
                        .query(policyQuery)
                        .topK(4)
                        .similarityThreshold(0.45)
                        .build()
        );
        if (docs == null || docs.isEmpty()) {
            return "NO_DISPUTE_POLICY_CHUNKS_FOUND";
        }
        return docs.stream()
                .map(d -> String.format("[Source: %s | Effective: %s]\n%s",
                        d.getMetadata().getOrDefault("source", "unknown"),
                        d.getMetadata().getOrDefault("effectiveDate", "unknown"),
                        d.getText()))
                .collect(Collectors.joining("\n---\n"));
    }
}
