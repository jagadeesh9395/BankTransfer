# BankTransfer Externalized Config Repository

This folder is a **standalone configuration repository** completely decoupled from the microservice codebases.

## Files
- `application.yml` — Shared Eureka and Actuator (`health,info,metrics,prometheus,circuitbreakers,refresh`) settings
- `account-service.yml` — Port `8081`, MySQL `account_db`, MongoDB audit logs
- `transaction-service.yml` — Port `8082`, MySQL `transaction_db`, MongoDB logs, Kafka producer
- `bank-gateway-service.yml` — Port `8080`, multipart limits, Spring Cloud Gateway routes
- `ai-intelligence-service.yml` — Port `8083`, Virtual Threads, MongoDB RAG, Kafka consumer, Resilience4j, Triage thresholds
- `ai-intelligence-service-local-ollama.yml` — Local Ollama (`192.168.50.1:11434/v1`, `qwen3.5:4b`)
- `ai-intelligence-service-cloud-groq.yml` — Cloud Groq (`https://api.groq.com/openai/v1`, `openai/gpt-oss-120b`)

## Switching to a Separate Remote Git Repo (Cloud Migration)
1. Initialize and push this `config-repo/` folder to its own GitHub/GitLab repository (e.g. `banktransfer-config-repo`).
2. Start `bank-config-server` with:
   ```bash
   CONFIG_SERVER_PROFILE=git
   CONFIG_GIT_URI=https://github.com/your-org/banktransfer-config-repo.git
   ```
3. **Zero changes** are needed in `account-service`, `transaction-service`, `bank-gateway-service`, or `ai-intelligence-service`—each service only points to `CONFIG_SERVER_URI` (`http://localhost:8888`) and pulls all configuration dynamically.
