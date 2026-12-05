# VoiceGuard AI – Technical Submission Report

**Challenge:** Yubi Engineering Campus Challenge – Problem 4 (AI Voice Agent Safety & Invariant Verification)

## 1. Problem & Architecture
Operating 100,000 autonomous banking voice calls daily (~1.16 calls/sec average, higher bursts) requires continuous, evidence-backed policy auditing where evaluation failures never masquerade as safe outcomes. VoiceGuard AI implements a **modular Spring Boot 4.2 monolith** paired with a **Python FastAPI contextual evaluator (`ai-engine`)**, **PostgreSQL** (Flyway-managed), **RabbitMQ** (durable queues + dead-letter exchange), and a **React supervisor console**.

```text
Caller/Voice Agent -> POST /api/v1/conversations -> Spring Boot API -> PostgreSQL
                                                        | (after commit)
                                                  RabbitMQ / Async Queue -> DLQ
                                                        |
                  DeterministicRuleEngine + Python ai-engine (/evaluate)
                                                        |
                              InvariantVerifier & RiskScorer -> Audit + Violations + Events
```

Rather than splitting ingestion, policy, and audit into network-coupled microservices, a single transactional Java service guarantees atomic state transitions and invariant checks while isolating Python multi-turn NLP/contextual analysis behind a bounded-timeout HTTP boundary (`HttpContextualAiEvaluator`).

## 2. Core Design Decisions & Domain Model
Five Flyway-versioned tables (`V1`–`V4`) enforce structural integrity:
- `conversations`: Stores normalized turns, metadata, SHA-256 `transcript_hash`, lifecycle `status`, and unique `external_id`.
- `policies`: Stores immutable `(policy_code, version)` rules (`REGEX_ANY`, `KEYWORD_ANY`, `CONDITIONAL_REQUIRED_PHRASE`). Publishing a new version deactivates prior versions without mutating historical rows. Five banking policies are seeded (`POL-LOAN-GUARANTEE`, `POL-PII-SENSITIVE-REQUEST`, `POL-MISLEADING-FINANCIAL-CLAIM`, `POL-MANDATORY-DISCLOSURE`, `POL-COERCIVE-COLLECTION`).
- `audits`: 1:1 with `conversations`, storing `status`, `verdict` (`SAFE`, `VIOLATION_DETECTED`, `INDETERMINATE`), `risk_score` (0–100), `policy_snapshot_json`, `policy_version_digest`, and human review fields (`POST /api/v1/audits/{id}/review`).
- `violations`: References `audit_id` and `policy_id`, storing `turn_index`, `speaker`, `evidence_quote`, `confidence`, `detector_source` (`DETERMINISTIC_RULE`, `AI_EVALUATOR`, `HYBRID`), and `recommended_action`.
- `audit_events` & `audit_jobs`: Append-only execution/review history, queue delay metrics (`queueDelayMs`), retry counts, and dead-letter recovery (`POST /api/v1/jobs/retry-dead-lettered`).

## 3. System Invariants & Automated Verification
Every invariant (`INV-01`–`INV-07`) is enforced in code/schema and verified by automated JUnit and Pytest suites:
- **INV-01 (No duplicate records):** `uk_conversations_external_id` constraint + `ConversationService` deduplication returning `409 Conflict`.
- **INV-02 (Terminal status):** Accepted conversations transition `RECEIVED -> QUEUED -> PROCESSING -> COMPLETED/FAILED`.
- **INV-03 (Valid policy reference):** Foreign key `fk_violations_policy` and `HttpContextualAiEvaluator` snapshot membership validation.
- **INV-04 (Evidence-backed violations):** DB constraint `chk_violations_evidence_non_empty`, `Violation` constructor guards, and `InvariantVerifier`.
- **INV-05 (Fail-closed AI errors):** `HttpContextualAiEvaluator` throws `AiEvaluationException` on HTTP errors, timeouts, or invalid payloads; `AuditService` records `FAILED` + `INDETERMINATE` (never `SAFE`).
- **INV-06 (Policy version preservation):** `Audit` stores immutable `policy_snapshot_json` and SHA-256 `policy_version_digest`.
- **INV-07 (Observable & recoverable failures):** Failed/dead-lettered jobs are queryable via `/api/v1/jobs` and replayable via `/api/v1/jobs/{id}/retry`.

## 4. Measured Evaluation & Benchmark Results
All measurements below were collected directly by running the packaged Spring Boot JAR (`dev` profile, H2 PostgreSQL compatibility mode, local async dispatcher) with the live Python `uvicorn` `ai-engine` on Windows (`tests/run_live_eval_and_benchmark.ps1`):

- **Automated Test Suites:**
  - Backend (`backend/mvnw test`): **24/24 tests passed** (unit + Spring Boot MockMvc integration + invariant failure/recovery tests).
  - AI Engine (`pytest`): **6/6 tests passed** (implicit multi-turn guarantees, indirect OTP readback, adversarial jailbreak compliance, FastAPI endpoints).
  - Frontend (`npm run build`): Vite production bundle built cleanly (`dist/`).
- **14-Case Labeled & Adversarial Dataset (`tests/adversarial/adversarial_results.json`):**
  - Precision: **1.00**, Recall: **1.00**, F1: **1.00**, Accuracy: **1.00** (9 TP, 5 TN, 0 FP, 0 FN; covers single-turn violations, multi-turn implicit guarantees, indirect OTP extraction, adversarial jailbreak resistance/compromise, and 20-turn transcripts).
  - Invariant checks: `INV-01` duplicate rejected (`409`), incomplete transcript rejected (`400`), `0` invariant failures.
- **200-Call Concurrent Load Benchmark (`tests/performance/benchmark_results.json`, 8 workers):**
  - Completed: **200/200** (`0.0%` failure rate) in **12.91 s**.
  - Measured throughput: **15.49 conversations/sec** (single-node dev profile; exceeds the ~1.16 calls/sec average for 100,000 daily calls).
  - End-to-end audit latency: **P50 = 497.13 ms**, **P95 = 607.48 ms**, **P99 = 861.09 ms**.
  - Queue delay: **P50 = 1.0 ms**, **P95 = 3.0 ms**, **P99 = 9.0 ms**.

## 5. Limitations & Next Steps
1. Docker Desktop was unavailable on the test host, so live PostgreSQL + RabbitMQ broker integration was validated via H2 PostgreSQL-mode migrations, Spring AMQP unit tests (`RabbitMqAuditConsumerTest`), and local async execution rather than multi-container Compose runtime.
2. `ai-engine` currently runs local multi-turn contextual NLP analyzers by default; an external LLM-as-a-judge adapter can be plugged in behind `ContextualEvaluator` without changing backend invariants.
