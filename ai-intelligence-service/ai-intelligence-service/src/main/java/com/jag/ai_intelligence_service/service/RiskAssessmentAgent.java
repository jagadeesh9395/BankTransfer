package com.jag.ai_intelligence_service.service;

import com.jag.ai_intelligence_service.dto.RiskAssessment;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

@Service
public class RiskAssessmentAgent {

    private static final String SYSTEM_PROMPT = """
            You are a Banking Fraud & Compliance Risk Triage Engine.
            You only receive transactions that were ALREADY flagged by deterministic MongoDB anomaly rules.
            Evaluate the transaction and metrics carefully and return a structured RiskAssessment:
            - score: integer 0-100 (70+ is high risk, 85+ requiresHold=true)
            - category: one of AMOUNT_SPIKE, VELOCITY_ABUSE, NEW_PAYEE_RISK, COMPOUND_ANOMALY
            - reasoning: clear 1-2 sentence compliance justification referencing the exact ₹ amounts and metrics
            - requiresHold: boolean indicating whether a temporary hold is required
            /no_think
            """;

    private final ChatClient chatClient;

    public RiskAssessmentAgent(ChatClient.Builder chatClientBuilder) {
        this.chatClient = chatClientBuilder
                .defaultSystem(SYSTEM_PROMPT)
                .build();
    }

    public RiskAssessment assessRisk(
            String txRef,
            String sourceAccount,
            String destinationAccount,
            String amount,
            String avg90DaySpend,
            long txCount90Days,
            long velocity1Hour,
            boolean newPayee,
            String reasons) {
        String userPrompt = String.format(
                """
                Transaction Reference: %s
                Source Account: %s
                Destination Account: %s
                Amount (INR): ₹%s
                90-Day Average Spend: ₹%s (over %d prior transactions)
                1-Hour Velocity: %d transactions
                New Payee: %s
                Flagged Reasons: %s
                """,
                txRef, sourceAccount, destinationAccount, amount, avg90DaySpend,
                txCount90Days, velocity1Hour, newPayee, reasons
        );

        return chatClient.prompt()
                .user(userPrompt)
                .call()
                .entity(RiskAssessment.class);
    }
}
