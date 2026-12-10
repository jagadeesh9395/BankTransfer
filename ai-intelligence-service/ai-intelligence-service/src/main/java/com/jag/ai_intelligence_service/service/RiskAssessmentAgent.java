package com.jag.ai_intelligence_service.service;

import com.jag.ai_intelligence_service.dto.RiskAssessment;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import dev.langchain4j.service.spring.AiService;

@AiService
public interface RiskAssessmentAgent {

    @SystemMessage(
            """
            You are a Banking Fraud & Compliance Risk Triage Engine.
            You only receive transactions that were ALREADY flagged by deterministic MongoDB anomaly rules.
            Evaluate the transaction and metrics carefully and return a structured RiskAssessment:
            - score: integer 0-100 (70+ is high risk, 85+ requiresHold=true)
            - category: one of AMOUNT_SPIKE, VELOCITY_ABUSE, NEW_PAYEE_RISK, COMPOUND_ANOMALY
            - reasoning: clear 1-2 sentence compliance justification referencing the exact ₹ amounts and metrics
            - requiresHold: boolean indicating whether a temporary hold is required
            """
    )
    @UserMessage(
            """
            Transaction Reference: {{txRef}}
            Source Account: {{sourceAccount}}
            Destination Account: {{destinationAccount}}
            Amount (INR): ₹{{amount}}
            90-Day Average Spend: ₹{{avg90DaySpend}} (over {{txCount90Days}} prior transactions)
            1-Hour Velocity: {{velocity1Hour}} transactions
            New Payee: {{newPayee}}
            Flagged Reasons: {{reasons}}
            """
    )
    RiskAssessment assessRisk(
            @V("txRef") String txRef,
            @V("sourceAccount") String sourceAccount,
            @V("destinationAccount") String destinationAccount,
            @V("amount") String amount,
            @V("avg90DaySpend") String avg90DaySpend,
            @V("txCount90Days") long txCount90Days,
            @V("velocity1Hour") long velocity1Hour,
            @V("newPayee") boolean newPayee,
            @V("reasons") String reasons
    );
}
