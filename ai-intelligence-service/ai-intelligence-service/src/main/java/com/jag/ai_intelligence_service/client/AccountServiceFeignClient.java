package com.jag.ai_intelligence_service.client;

import com.jag.ai_intelligence_service.dto.AccountProfileDto;
import com.jag.ai_intelligence_service.dto.DeviceHistoryDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

@FeignClient(name = "account-service")
public interface AccountServiceFeignClient {

    @GetMapping("/api/v1/accounts/{accountNumber}/profile")
    AccountProfileDto getAccountProfile(@PathVariable("accountNumber") String accountNumber);

    @GetMapping("/api/v1/accounts/{accountNumber}/device-history")
    List<DeviceHistoryDto> getDeviceHistory(@PathVariable("accountNumber") String accountNumber);
}
