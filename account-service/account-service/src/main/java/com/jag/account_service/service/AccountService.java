package com.jag.account_service.service;

import com.jag.account_service.dto.AccountProfileResponse;
import com.jag.account_service.dto.AccountRequest;
import com.jag.account_service.dto.AccountResponse;
import com.jag.account_service.dto.UserAccountContextResponse;
import com.jag.account_service.entity.nosql.AccountAuditLog;
import com.jag.account_service.entity.sql.Account;
import com.jag.account_service.entity.sql.AccountStatus;
import com.jag.account_service.entity.sql.Customer;
import com.jag.account_service.repository.nosql.AccountAuditRepository;
import com.jag.account_service.repository.sql.AccountRepository;
import com.jag.account_service.repository.sql.CustomerRepository;
import com.jag.account_service.util.AccountCustomerUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AccountService {

    private final AccountRepository accountRepository;
    private final CustomerRepository customerRepository;
    private final AccountAuditRepository accountAuditRepository;
    private final AccountCustomerUtil accountCustomerUtil;

    @Transactional
    public AccountResponse createAccount(AccountRequest request) {
        if (!customerRepository.existsById(request.customerId())) {
            throw new IllegalArgumentException("Customer not found: " + request.customerId());
        }
        if (accountRepository.findByAccountNumber(request.accountNumber()).isPresent()) {
            throw new IllegalArgumentException("Account already exists: " + request.accountNumber());
        }

        LocalDateTime now = LocalDateTime.now();
        Account account = Account.builder()
                .accountNumber(request.accountNumber())
                .customerId(request.customerId())
                .balance(request.balance())
                .status(AccountStatus.ACTIVE)
                .createdAt(now)
                .updatedAt(now)
                .build();

        return AccountResponse.from(accountRepository.save(account));
    }

    @Transactional(readOnly = true)
    public AccountProfileResponse getAccountProfile(String accountNumber) {
        Account account = accountRepository.findByAccountNumber(accountNumber)
                .orElseThrow(() -> new IllegalArgumentException("Account not found: " + accountNumber));
        Customer customer = customerRepository.findById(account.getCustomerId()).orElse(null);

        return new AccountProfileResponse(
                account.getAccountNumber(),
                account.getCustomerId(),
                customer != null ? customer.getName() : "UNKNOWN",
                customer != null ? customer.getEmail() : "UNKNOWN",
                customer != null && Boolean.TRUE.equals(customer.getKycVerified()),
                account.getBalance(),
                account.getStatus(),
                account.getCreatedAt(),
                account.getUpdatedAt()
        );
    }

    public List<AccountAuditLog> getDeviceHistory(String accountNumber) {
        return accountAuditRepository.findByAccountNumberOrderByTimestampDesc(accountNumber);
    }

    @Transactional(readOnly = true)
    public UserAccountContextResponse getUserAccountContext(String username) {
        String resolvedUser = (username == null || username.isBlank()) ? "anonymous" : username.trim();
        String customerName = accountCustomerUtil.getCustomerNameByUsername(resolvedUser);
        String accountNumber = accountCustomerUtil.getAccountNumberByUsername(resolvedUser);

        if (customerName == null || customerName.isBlank()) {
            customerName = "Guest";
        }
        java.math.BigDecimal balance = null;
        if (accountNumber != null && !accountNumber.isBlank()) {
            balance = accountRepository.findByAccountNumber(accountNumber)
                    .map(Account::getBalance)
                    .orElse(null);
        } else {
            accountNumber = "N/A";
        }

        return new UserAccountContextResponse(resolvedUser, customerName, accountNumber, balance);
    }
}
