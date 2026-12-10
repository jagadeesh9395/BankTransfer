package com.jag.ai_intelligence_service.client;

import com.jag.ai_intelligence_service.dto.AccountProfileDto;
import com.jag.ai_intelligence_service.dto.DeviceHistoryDto;
import com.jag.ai_intelligence_service.dto.TransactionDto;
import com.jag.ai_intelligence_service.dto.TransferRequestDto;
import com.jag.ai_intelligence_service.dto.UserAccountContextDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@FeignClient(name = "account-service")
public interface AccountServiceFeignClient {

    @GetMapping("/api/v1/accounts/{accountNumber}/profile")
    AccountProfileDto getAccountProfile(@PathVariable("accountNumber") String accountNumber);

    @GetMapping("/api/v1/accounts/{accountNumber}/device-history")
    List<DeviceHistoryDto> getDeviceHistory(@PathVariable("accountNumber") String accountNumber);

    @GetMapping("/api/v1/accounts/user-context")
    UserAccountContextDto getUserContext(@RequestParam("username") String username);

    @PostMapping("/api/v1/accounts/transfers")
    TransactionDto initiateTransfer(@RequestBody TransferRequestDto request);
}
