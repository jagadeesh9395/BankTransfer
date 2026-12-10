package com.jag.ai_intelligence_service.client;

import com.jag.ai_intelligence_service.dto.TransactionDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@FeignClient(name = "transaction-service")
public interface TransactionServiceFeignClient {

    @GetMapping("/api/v1/transactions")
    List<TransactionDto> getTransactionsByAccount(@RequestParam("accountNumber") String accountNumber);
}
