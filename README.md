# BankTransfer — Event-Driven Microservices & Enterprise AI Platform

A Java 21 / Spring Boot / Spring Cloud banking platform featuring real-time fund transfers, an interactive holographic AI banking assistant, a strictly grounded Compliance & Policy RAG Copilot, event-driven Kafka anomaly triage, and autonomous agentic dispute resolution with PII guardrails and Resilience4j circuit breakers.

---

## System Architecture

```mermaid
flowchart LR
    UI["Holographic AI Chat UI\n(HTML/CSS/JS)"] --> GW["bank-gateway-service\n(:8080)"]
    GW --> ACC["account-service\n(:8081)"]
    GW --> TXN["transaction-service\n(:8082)"]
    GW --> AI["ai-intelligence-service\n(:8083 | Virtual Threads)"]

    ACC <--> EUR["bank-eureka-server\n(:8761)"]
    TXN <--> EUR
    AI <--> EUR
    GW <--> EUR

    ACC --> MYSQL_ACC[("MySQL\naccount_db")]
    ACC --> MONGO_ACC[("MongoDB\naudit_logs")]
    TXN --> MYSQL_TXN[("MySQL\ntransaction_db")]
    TXN --> MONGO_TXN[("MongoDB\ntransaction_logs")]

    TXN -- "TransactionSettledEvent" --> KAFKA["Apache Kafka\ntransaction-settled-events"]
    KAFKA --> AI

    AI --> MONGO_AI[("MongoDB\npolicy_vectors / settled_transactions\nrisk_assessments / dispute_tickets")]
    AI -- "OpenFeign" --> ACC
    AI -- "OpenFeign" --> TXN

    AI -- "PII Redacted + Circuit Breaker" --> OLLAMA["Local Ollama\n192.168.50.1:11434 (qwen3.5:4b)"]
    AI -- "PII Redacted + Circuit Breaker" --> GROQ["Cloud Groq\napi.groq.com (gpt-oss-120b)"]
```

---

## Microservices Overview

| Service | Port | Responsibilities |
| :--- | :--- | :--- |
| `bank-eureka-server` | `8761` | Service registry and discovery |
| `bank-gateway-service` | `8080` | Spring Cloud Gateway routing (`/api/v1/accounts/**`, `/api/v1/transactions/**`, `/api/v1/intelligence/**`, `/api/v1/copilot/**`, `/api/v1/triage/**`, `/api/v1/disputes/**`) |
| `account-service` | `8081` | Customer & account management, auth, transfers, holographic AI chat UI, read-only profile & device-history diagnostics |
| `transaction-service` | `8082` | Idempotent ledger persistence (MySQL), async audit logging (MongoDB), and Kafka `TransactionSettledEvent` publishing |
| `ai-intelligence-service` | `8083` | Java 21 Virtual Threads, dual LLM provider profiles, Policy RAG Copilot, Kafka anomaly triage, agentic dispute resolution, PII guardrails, Resilience4j, and Micrometer observability |

---

## Key AI & Engineering Capabilities

### 1. Dual LLM Provider Profiles & Java 21 Virtual Threads
- `spring.threads.virtual.enabled=true` handles concurrent LLM HTTP I/O without blocking servlet threads.
- Switch model providers via Spring profiles:
  - `local-ollama` (default): `http://192.168.50.1:11434` (`qwen3.5:4b` + `nomic-embed-text`)
  - `cloud-groq`: `https://api.groq.com/openai` (`openai/gpt-oss-120b` via `GROQ_API_KEY`)

### 2. Compliance & Policy RAG Pipeline
- **Ingestion**: `POST /api/v1/copilot/ingest` uses Apache Tika (`TikaDocumentReader`) + `TokenTextSplitter` to chunk banking policy PDFs, fee schedules, and dispute rules with `category` and `effectiveDate` metadata into MongoDB (`MongoPolicyVectorStore`).
- **Strict Grounding**: `POST /api/v1/copilot/query` is backed by Spring AI `RetrievalAugmentationAdvisor` + `ContextualQueryAugmenter` (`allowEmptyContext=false`), returning `"INSUFFICIENT_POLICY_CONTEXT"` whenever the answer is not present in retrieved chunks.

### 3. Event-Driven Anomaly Triage
- `transaction-service` publishes `TransactionSettledEvent` to Kafka topic `transaction-settled-events`.
- `TransactionAnomalyConsumer` first runs deterministic **MongoDB Aggregations** (`90-day average spend`, `1-hour velocity`, and `new-payee` checks) in `AnomalyDetectionService`.
- **Cost & Latency Gate**: Only flagged anomalies invoke the LangChain4j `@AiService` (`RiskAssessmentAgent`), mapping output directly to `RiskAssessment(int score, String category, String reasoning, boolean requiresHold)`.

### 4. Agentic Tool Calling for Dispute Resolution
- `DisputeDiagnosticTools` exposes read-only Spring AI `@Tool`s backed by OpenFeign (`getAccountProfile`, `getRecentTransactions`, `checkDeviceHistory`, `lookupDisputePolicy`).
- `POST /api/v1/disputes/submit` autonomously gathers cross-service context, cross-references the RAG dispute policy, and drafts a `DisputeResolutionTicket` (`PENDING_HUMAN_APPROVAL`) for human review via `POST /api/v1/disputes/{ticketId}/decision`.

### 5. Guardrails, Resilience & Observability
- **PII Redaction (`PiiRedactionService`)**: Regex-based redaction of Aadhaar, PAN, card numbers, email addresses, and Indian phone numbers before prompts leave the network.
- **Circuit Breakers (`Resilience4j`)**: Wraps all LLM calls (`llmCircuitBreaker`), falling back to deterministic rule-based risk scoring and manual-review routing if Ollama/Groq times out or opens.
- **Observability (`Micrometer` + `Actuator`)**:
  - `GET /actuator/metrics/ai.llm.call.latency` (percentiles p50, p95, p99 by `operation`, `provider`, `model`)
  - `GET /actuator/metrics/ai.llm.calls.total`
  - `GET /actuator/metrics/ai.llm.fallbacks.total`
  - `GET /actuator/metrics/ai.llm.pii.redactions.total`
  - `GET /actuator/prometheus` and `GET /actuator/circuitbreakers`

---

## Running Locally

```bash
# 1. Start Eureka Server (:8761) & Gateway (:8080)
# 2. Start account-service (:8081) & transaction-service (:8082)
# 3. Start ai-intelligence-service (:8083) with local Ollama:
cd ai-intelligence-service/ai-intelligence-service
mvn spring-boot:run

# Or with Cloud Groq:
mvn spring-boot:run -Dspring-boot.run.profiles=cloud-groq
```
