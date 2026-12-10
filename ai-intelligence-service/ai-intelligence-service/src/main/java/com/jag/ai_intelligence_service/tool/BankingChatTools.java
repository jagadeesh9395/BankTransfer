package com.jag.ai_intelligence_service.tool;

import com.jag.ai_intelligence_service.client.AccountServiceFeignClient;
import com.jag.ai_intelligence_service.client.TransactionServiceFeignClient;
import com.jag.ai_intelligence_service.dto.AccountProfileDto;
import com.jag.ai_intelligence_service.dto.TransactionDto;
import com.jag.ai_intelligence_service.dto.TransferRequestDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

@Slf4j
@Component
@RequiredArgsConstructor
public class BankingChatTools {

    private static final Locale INDIA_LOCALE = Locale.forLanguageTag("en-IN");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final AccountServiceFeignClient accountServiceFeignClient;
    private final TransactionServiceFeignClient transactionServiceFeignClient;

    @Tool(description = "Get transactions by account number (amounts are already in INR)")
    public String getTransactionByAccountNumber(
            @ToolParam(description = "Bank account number, e.g. ACC001") String accountNumber) {
        log.info("@Tool getTransactionByAccountNumber invoked for accountNumber={}", accountNumber);
        List<TransactionDto> transactions = transactionServiceFeignClient.getTransactionsByAccount(accountNumber);
        if (transactions == null || transactions.isEmpty()) {
            return "No transactions found for account " + accountNumber + ".";
        }

        StringBuilder sb = new StringBuilder();
        sb.append("Transactions for ").append(accountNumber).append(" (all amounts in INR):\n");
        sb.append("| Date | Type | Amount | Counterparty | Status |\n");
        sb.append("|------|------|--------|--------------|--------|\n");

        for (TransactionDto tx : transactions) {
            boolean isOut = accountNumber != null && accountNumber.equalsIgnoreCase(tx.sourceAccount());
            String type = isOut ? "Transfer Out" : "Transfer In";
            String counterparty = isOut ? tx.destinationAccount() : tx.sourceAccount();
            String date = tx.timestamp() != null ? tx.timestamp().format(DATE_FMT) : "-";
            String amount = formatInr(tx.amount());
            sb.append("| ").append(date)
              .append(" | ").append(type)
              .append(" | ").append(amount)
              .append(" | ").append(counterparty)
              .append(" | ").append(tx.status())
              .append(" |\n");
        }
        return sb.toString();
    }

    @Tool(description = "Get account balance by account number (returns exact balance in INR)")
    public String getAccountBalanceByAccountNumber(
            @ToolParam(description = "Bank account number, e.g. ACC001") String accountNumber) {
        log.info("@Tool getAccountBalanceByAccountNumber invoked for accountNumber={}", accountNumber);
        AccountProfileDto profile = accountServiceFeignClient.getAccountProfile(accountNumber);
        if (profile == null || profile.balance() == null) {
            return "Account balance not available for " + accountNumber;
        }
        return "Exact balance for " + accountNumber + ": " + formatInr(profile.balance());
    }

    @Tool(description = "Initiate transfer between accounts in INR")
    public String initiateTransfer(
            @ToolParam(description = "Source account number, e.g. ACC001") String fromAccount,
            @ToolParam(description = "Destination account number, e.g. ACC003") String toAccount,
            @ToolParam(description = "Transfer amount in INR") BigDecimal amount) {
        log.info("@Tool initiateTransfer invoked: {} -> {} : {}", fromAccount, toAccount, amount);
        String performedBy = "AI-Orchestrator";
        try {
            AccountProfileDto profile = accountServiceFeignClient.getAccountProfile(fromAccount);
            if (profile != null && profile.customerName() != null) {
                performedBy = profile.customerName();
            }
        } catch (Exception ignored) {
        }

        TransactionDto tx = accountServiceFeignClient.initiateTransfer(
                new TransferRequestDto(fromAccount, toAccount, amount, performedBy)
        );
        return String.format(
                "Transfer %s: Reference=%s, From=%s, To=%s, Amount=%s",
                tx.status(),
                tx.transactionReference(),
                tx.sourceAccount(),
                tx.destinationAccount(),
                formatInr(tx.amount())
        );
    }

    private String formatInr(BigDecimal amount) {
        if (amount == null) {
            return "₹0.00";
        }
        NumberFormat nf = NumberFormat.getNumberInstance(INDIA_LOCALE);
        nf.setMinimumFractionDigits(2);
        nf.setMaximumFractionDigits(2);
        return "₹" + nf.format(amount.setScale(2, RoundingMode.HALF_UP));
    }
}
