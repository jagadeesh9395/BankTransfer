package com.jag.account_service.controller;

import com.jag.account_service.dto.AccountProfileResponse;
import com.jag.account_service.dto.AccountRequest;
import com.jag.account_service.dto.AccountResponse;
import com.jag.account_service.dto.UserAccountContextResponse;
import com.jag.account_service.entity.nosql.AccountAuditLog;
import com.jag.account_service.service.AccountService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/accounts")
@RequiredArgsConstructor
public class AccountController {

    private final AccountService accountService;

    @PostMapping
    public ResponseEntity<AccountResponse> createAccount(@Valid @RequestBody AccountRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(accountService.createAccount(request));
    }

    @GetMapping("/{accountNumber}/profile")
    public ResponseEntity<AccountProfileResponse> getAccountProfile(@PathVariable String accountNumber) {
        return ResponseEntity.ok(accountService.getAccountProfile(accountNumber));
    }

    @GetMapping("/{accountNumber}/device-history")
    public ResponseEntity<List<AccountAuditLog>> getDeviceHistory(@PathVariable String accountNumber) {
        return ResponseEntity.ok(accountService.getDeviceHistory(accountNumber));
    }

    @GetMapping("/user-context")
    public ResponseEntity<UserAccountContextResponse> getUserContext(@RequestParam(required = false) String username) {
        return ResponseEntity.ok(accountService.getUserAccountContext(username));
    }
}
