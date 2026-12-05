# VoiceGuard AI

AI Voice Agent Safety & Invariant Verification Platform (Yubi Engineering Campus Challenge – Problem 4).

## One-Command Execution Routine

Start the full 5-container stack (`postgres`, `rabbitmq`, `ai-engine`, `backend`, `frontend`) and run the end-to-end sample evaluation & invariant suite:

```bash
docker compose up -d --build && ai-engine/.venv/Scripts/python.exe tests/adversarial/run_adversarial_suite.py --base-url http://localhost:8080
```

*(On Linux/macOS or if `httpx` is installed globally, replace `ai-engine/.venv/Scripts/python.exe` with `python3` / `python`. Open the Supervisor UI at `http://localhost:3000` or stop with `docker compose down`.)*

On Windows without Docker, run the packaged `dev`-profile evaluation & 200-call benchmark script directly:

```powershell
powershell -ExecutionPolicy Bypass -File tests/run_live_eval_and_benchmark.ps1
```

## Repository Structure

```text
voiceguard-ai/
├── README.md
├── SUBMISSION.md         # <=800-word technical report
├── Dockerfile            # Multi-stage Java 25 Spring Boot backend image
├── docker-compose.yml    # PostgreSQL, RabbitMQ, ai-engine, backend, frontend
├── backend/              # Java + Spring Boot modular monolith
├── ai-engine/            # Python FastAPI contextual evaluation service
├── frontend/             # React + Vite supervisor audit console
├── dataset/              # Sample & labeled evaluation/adversarial datasets
├── tests/                # Adversarial & performance benchmark suites
└── docs/                 # Architecture docs & AI assistance audit log
```

## Implemented Milestones

- **Milestone 1:** Conversation ingestion API (`POST /api/v1/conversations`, `GET /api/v1/conversations/{id}`, `GET /api/v1/conversations`), Flyway `V1`, SHA-256 transcript hashing, `INV-01` duplicate rejection (`409 Conflict`).
- **Milestone 2:** Configurable versioned policy engine (`V2`, `V3`, 5 seeded banking rules), deterministic rule engine, `InvariantVerifier`, `RiskScorer`, audit & violation APIs, and human review (`POST /api/v1/audits/{id}/review`).
- **Milestone 3:** RabbitMQ async topology (`voiceguard.audit.exchange` / `queue` / `dlx` / `dlq`), `V4` `audit_jobs` queue-delay & retry tracking, and recovery APIs (`POST /api/v1/jobs/retry-dead-lettered`).
- **Milestone 4:** Python FastAPI `ai-engine` (`GET /health`, `POST /evaluate`) for multi-turn contextual & adversarial detection + Spring Boot `HttpContextualAiEvaluator` with `INV-05` fail-closed handling.
- **Milestone 5:** React supervisor dashboard (`frontend/`), Docker Compose stack, labeled evaluation dataset (`dataset/evaluation/voiceguard_eval_dataset.json`), adversarial & 200-call benchmark runners (`tests/run_live_eval_and_benchmark.ps1`), and [SUBMISSION.md](SUBMISSION.md).

## Running Automated Test Suites

```bash
# Backend unit & integration tests (24 tests)
cd backend && ./mvnw test

# Python AI engine tests (6 tests)
cd ai-engine && ./.venv/Scripts/python.exe -m pytest -v

# Frontend production build
cd frontend && npm run build
```
