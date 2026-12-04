package com.jag.account_service.tool;

import com.jag.account_service.dto.TransactionResponse;
import com.jag.account_service.service.AccountTransferService;
import com.jag.account_service.util.AccountCustomerUtil;
import dev.langchain4j.agent.tool.Tool;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AccountTransferTool {

    private static final Locale INDIA_LOCALE = Locale.forLanguageTag("en-IN");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final AccountTransferService accountTransferService;
    private final AccountCustomerUtil accountCustomerUtil;

    @Tool("Get transactions by account number (amounts are already in INR)")
    public String getTransactionByAccountNumber(String accountNumber) {
        System.out.println("Tool called -> getTransactionByAccountNumber: " + accountNumber);
        List<TransactionResponse> transactions = accountTransferService.getTransactionByAccountNumber(accountNumber);
        if (transactions == null || transactions.isEmpty()) {
            return "No transactions found for account " + accountNumber + ".";
        }

        StringBuilder sb = new StringBuilder();
        sb.append("Transactions for ").append(accountNumber).append(" (all amounts in INR):\n");
        sb.append("| Date | Type | Amount | Counterparty | Status |\n");
        sb.append("|------|------|--------|--------------|--------|\n");

        for (TransactionResponse tx : transactions) {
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

    @Tool("Get account balance by account number (returns exact balance in INR)")
    public String getAccountBalanceByAccountNumber(String accountNumber) {
        System.out.println("Tool called -> getAccountBalance: " + accountNumber);
        Double balance = accountTransferService.getAccountBalanceByAccountNumber(accountNumber);
        if (balance == null) {
            return "Account balance not available for " + accountNumber;
        }
        return "Exact balance for " + accountNumber + ": " + formatInr(BigDecimal.valueOf(balance));
    }

    @Tool("Initiate transfer between accounts in INR")
    public String initiateTransfer(String fromAccount, String toAccount, BigDecimal amount) {
        System.out.println("Tool called -> initiateTransfer: " + fromAccount + " -> " + toAccount + " : " + amount);
        String authenticatedAccount = accountCustomerUtil.getAuthenticatedAccountNumber();
        String performedBy = accountCustomerUtil.getPerformedBy(fromAccount);
        String customerName = accountCustomerUtil.getCustomerName(performedBy);

        if (authenticatedAccount != null && !authenticatedAccount.isBlank()) {
            fromAccount = authenticatedAccount;
            performedBy = accountCustomerUtil.getPerformedBy(fromAccount);
            customerName = accountCustomerUtil.getCustomerName(performedBy);
        }

        TransactionResponse tx = accountTransferService.initiateTransfer(fromAccount, toAccount, amount, customerName);
        return String.format(
                "Transfer %s: Reference=%s, From=%s, To=%s, Amount=%s",
                tx.status(),
                tx.transactionReference(),
                tx.sourceAccount(),
                tx.destinationAccount(),
                formatInr(tx.amount()));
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
