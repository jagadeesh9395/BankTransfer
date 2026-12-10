package com.jag.ai_intelligence_service.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class PiiRedactionService {

    private static final Pattern AADHAAR_PATTERN = Pattern.compile("\\b\\d{4}[\\s-]?\\d{4}[\\s-]?\\d{4}\\b");
    private static final Pattern PAN_PATTERN = Pattern.compile("\\b[A-Z]{5}\\d{4}[A-Z]\\b");
    private static final Pattern CARD_PATTERN = Pattern.compile("\\b(?:\\d[ -]*?){13,16}\\b");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("\\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}\\b");
    private static final Pattern PHONE_PATTERN = Pattern.compile("\\b(?:\\+91[\\s-]?)?[6-9]\\d{9}\\b");

    private final LlmMetricsService llmMetricsService;

    public String redact(String input) {
        if (input == null || input.isBlank()) {
            return input;
        }
        String sanitized = input;
        sanitized = CARD_PATTERN.matcher(sanitized).replaceAll("[REDACTED_CARD]");
        sanitized = AADHAAR_PATTERN.matcher(sanitized).replaceAll("[REDACTED_AADHAAR]");
        sanitized = PAN_PATTERN.matcher(sanitized).replaceAll("[REDACTED_PAN]");
        sanitized = EMAIL_PATTERN.matcher(sanitized).replaceAll("[REDACTED_EMAIL]");
        sanitized = PHONE_PATTERN.matcher(sanitized).replaceAll("[REDACTED_PHONE]");

        if (!sanitized.equals(input)) {
            llmMetricsService.recordPiiRedaction();
        }
        return sanitized;
    }
}
