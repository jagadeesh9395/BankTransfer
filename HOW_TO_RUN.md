# How to Run BankTransfer (Step-by-Step Guide)

## 1. Background Infrastructure (Start These First)

Before starting the Java microservices, make sure these background services are running:

| Dependency | Port / Address | Required For |
| :--- | :--- | :--- |
| **MySQL** | `localhost:3306` | `account-service` (`account_db`) & `transaction-service` (`transaction_db`) |
| **MongoDB** | `localhost:27017` | Audit logs, Policy RAG vectors, Anomaly Triage, Dispute Tickets |
| **Apache Kafka** | `localhost:9092` | Event-driven Anomaly Triage (`transaction-settled-events` topic) |
| **Ollama (Mac mini M2)** | `192.168.50.1:11434` | Local AI Chat, RAG embeddings, Anomaly Triage, Dispute Agent |

### Required Ollama Models
Run these on your Mac mini M2 (`192.168.50.1`) if not already pulled:

```bash
ollama pull qwen3.5:4b
ollama pull nomic-embed-text
```
- `qwen3.5:4b`: Chat, tool calling, structured `RiskAssessment`, and dispute ticket drafting.
- `nomic-embed-text`: Required for Policy Copilot (RAG) document vectorization and similarity search.

*(Optional: To use Cloud Groq instead of local Ollama, set `GROQ_API_KEY` and run `.\start-all-services.ps1 -AiProfile cloud-groq`.)*

---

## 2. Start All Microservices in Exact Order

Simply **double-click `start-all-services.bat`** (or run `.\start-all-services.ps1` in PowerShell).

It automatically checks MySQL, MongoDB, Kafka, and Ollama, then launches all 6 services in the exact dependency sequence:

1. `bank-eureka-server` (`:8761`) — Service Registry (starts first)
2. `bank-config-server` (`:8888`) — Local Config Server (`config-repo/`)
3. `account-service` (`:8081`) — Accounts, Auth, Transfers & Holographic UI
4. `transaction-service` (`:8082`) — Ledger & Kafka Producer
5. `ai-intelligence-service` (`:8083`) — Policy RAG, Kafka Anomaly Triage & Dispute Agent
6. `bank-gateway-service` (`:8080`) — API Gateway

---

## 3. Open the UI

- **Recommended (via API Gateway)**: http://localhost:8080
- **Direct Account Service**: http://localhost:8081
- **Eureka Service Registry**: http://localhost:8761
