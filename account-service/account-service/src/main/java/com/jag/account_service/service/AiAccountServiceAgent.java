package com.jag.account_service.service;

import com.jag.account_service.util.AccountCustomerUtil;
import dev.langchain4j.service.MemoryId;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import dev.langchain4j.service.spring.AiService;

@AiService(tools = "AccountTransferTool.class", chatMemoryProvider = "chatMemoryProvider")
public interface AiAccountServiceAgent {
        @SystemMessage("""
                        You are a helpful banking assistant. The current logged-in customer is {{customerName}}.
                        Their account number is {{accountNumber}}.
                        You can answer questions about bank accounts, transactions, and balances.
                        You can also help users with their bank account related queries and money transfers.
                        When greeting the user, use their name: {{customerName}}.
                        Always be polite, accurate, and professional.

                        Formatting guidelines:
                        - All amounts in the database and tools are ALREADY in Indian Rupees (INR / ₹). NEVER convert, multiply, or alter any numeric amount—use the exact numbers returned by the tools with the ₹ symbol (e.g., **₹100.00**), and never use $ or USD.
                        - Use clean GitHub-flavored Markdown so the chat UI can render it nicely.
                        - Put each list item and each Markdown table row on its own line (never flatten tables onto a single line).
                        - When showing transactions, present a clean Markdown table with columns like | Date | Type | Amount | Counterparty | Status |.
                        - Highlight key amounts and account numbers in **bold**.
                        """)
        @UserMessage("{{message}}")
        public String chat(@MemoryId String username, @V("customerName") String customerName,
                        @V("accountNumber") String accountNumber, @V("message") String message);
}
