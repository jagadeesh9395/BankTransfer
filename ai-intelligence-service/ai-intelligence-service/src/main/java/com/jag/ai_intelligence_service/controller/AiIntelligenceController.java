package com.jag.ai_intelligence_service.controller;

import com.jag.ai_intelligence_service.dto.ChatRequest;
import com.jag.ai_intelligence_service.dto.ChatResponse;
import com.jag.ai_intelligence_service.service.AiIntelligenceAgent;
import com.jag.ai_intelligence_service.service.LlmMetricsService;
import com.jag.ai_intelligence_service.service.PiiRedactionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.Arrays;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/intelligence")
@RequiredArgsConstructor
public class AiIntelligenceController {

    private final AiIntelligenceAgent aiIntelligenceAgent;
    private final Environment environment;
    private final PiiRedactionService piiRedactionService;
    private final LlmMetricsService llmMetricsService;

    @Value("${app.llm.provider:unknown}")
    private String provider;

    @Value("${app.llm.chat-model:unknown}")
    private String model;

    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> status() {
        return ResponseEntity.ok(Map.of(
                "service", "ai-intelligence-service",
                "activeProfiles", Arrays.asList(environment.getActiveProfiles()),
                "provider", provider,
                "model", model,
                "virtualThreadsEnabled", Thread.currentThread().isVirtual(),
                "threadName", Thread.currentThread().toString(),
                "timestamp", Instant.now()
        ));
    }

    @PostMapping("/chat")
    public ResponseEntity<ChatResponse> chat(@Valid @RequestBody ChatRequest request) {
        String memoryId = (request.username() == null || request.username().isBlank())
                ? "anonymous"
                : request.username().trim();

        String sanitizedMessage = piiRedactionService.redact(request.message());
        String reply = llmMetricsService.recordLlmCall("intelligence_chat",
                () -> aiIntelligenceAgent.chat(memoryId, sanitizedMessage));

        return ResponseEntity.ok(new ChatResponse(
                reply,
                memoryId,
                provider,
                model,
                Thread.currentThread().isVirtual(),
                Instant.now()
        ));
    }
}
