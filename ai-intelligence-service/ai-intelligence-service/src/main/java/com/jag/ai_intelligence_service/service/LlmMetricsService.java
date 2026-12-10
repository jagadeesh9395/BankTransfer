package com.jag.ai_intelligence_service.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

@Service
@RequiredArgsConstructor
public class LlmMetricsService {

    private final MeterRegistry meterRegistry;

    @Value("${app.llm.provider:unknown}")
    private String provider;

    @Value("${app.llm.chat-model:unknown}")
    private String model;

    public <T> T recordLlmCall(String operation, Supplier<T> supplier) {
        long startNanos = System.nanoTime();
        try {
            T result = supplier.get();
            Counter.builder("ai.llm.calls.total")
                    .tag("operation", operation)
                    .tag("provider", provider)
                    .tag("outcome", "success")
                    .register(meterRegistry)
                    .increment();
            return result;
        } catch (RuntimeException ex) {
            Counter.builder("ai.llm.calls.total")
                    .tag("operation", operation)
                    .tag("provider", provider)
                    .tag("outcome", "error")
                    .register(meterRegistry)
                    .increment();
            throw ex;
        } finally {
            long elapsedNanos = System.nanoTime() - startNanos;
            Timer.builder("ai.llm.call.latency")
                    .description("Latency of LLM inference calls")
                    .tag("operation", operation)
                    .tag("provider", provider)
                    .tag("model", model)
                    .publishPercentiles(0.5, 0.95, 0.99)
                    .register(meterRegistry)
                    .record(elapsedNanos, TimeUnit.NANOSECONDS);
        }
    }

    public void recordFallback(String operation) {
        Counter.builder("ai.llm.fallbacks.total")
                .tag("operation", operation)
                .tag("provider", provider)
                .register(meterRegistry)
                .increment();
    }

    public void recordPiiRedaction() {
        Counter.builder("ai.llm.pii.redactions.total")
                .description("Count of prompts/payloads where PII was redacted before LLM call")
                .register(meterRegistry)
                .increment();
    }
}
