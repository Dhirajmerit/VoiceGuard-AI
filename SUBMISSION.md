# VoiceGuard AI – Technical Submission Report

**Submission Header:** Problem 4 – AI Voice Agent Safety & Invariant Verification  
**Candidate Name:** Dhiraj Yogesh Patil  
**Institution & Roll Identifier:** VIT Bhopal University | 23BCE11060  
**GitHub Repository Link:** https://github.com/Dhirajmerit/Yubi_Assignment  
**Target Commit Hash:** Final frozen `main` SHA at submission (prior verified Docker baseline: `8aa5fde37bfe2f16ee9d94428a0562102113ad4b`)

## 1. Problem Definition
Operating 100,000 autonomous banking voice calls daily (~1.16 calls/sec average, higher bursts) requires continuous, auditable compliance verification. Voice agents can promise unauthorized loan approvals, request OTP/CVV credentials, omit mandatory disclosures, or fail under multi-turn/adversarial jailbreaks. Critically, evaluator timeouts or crashes must never silently produce `SAFE` verdicts.

## 2. Solution Approach with Usecase
1. **Ingest:** Voice agents `POST /api/v1/conversations` with speaker turns and `externalId`.
2. **Persist & Enqueue:** Spring Boot hashes transcripts (`SHA-256`), rejects duplicates (`409`), saves `QUEUED` state in PostgreSQL, and publishes `AuditJobMessage` to RabbitMQ post-commit.
3. **Evaluate:** Consumers run `DeterministicRuleEngine` and `HttpContextualAiEvaluator` (`POST /evaluate` on Python `ai-engine`), merging findings through `InvariantVerifier` and `RiskScorer` (`0–100`).
4. **Review & Recover:** Supervisors review evidence in the React UI (`POST /api/v1/audits/{id}/review`) and replay dead-lettered jobs (`POST /api/v1/jobs/retry-dead-lettered`).

**Trade-Off Rationale:** A modular Spring Boot monolith with a bounded-timeout Python NLP sidecar ensures ACID transitions without distributed transaction complexity while keeping NLP analyzers independently swappable.

## 3. User Interface Design
The React + Vite console (`frontend/`, port `3000`, Nginx proxy `/api/v1/*`) provides: **Audits** (verdict filters, risk scores, turn-level evidence quotes), **Sample Transcript Launcher** (preset violation/safe calls), **Policies** manager, **Jobs & DLQ** replay view, and **Human Review** workflow.

## 4. System Architecture & Technical Approach
- **Backend:** Java 25, Spring Boot 4.2.0, Flyway (`V1`–`V4` across `conversations`, `policies`, `audits`, `violations`, `audit_events`, `audit_jobs`), HikariCP, Jackson 3.
- **Messaging:** RabbitMQ durable direct exchange/queue (`voiceguard.audit.exchange` → `voiceguard.audit.queue`) with dead-letter routing (`voiceguard.audit.dlx` → `voiceguard.audit.dlq`), manual ACK/NACK, and `LocalAsyncAuditJobDispatcher` (`dev` fallback).
- **Policy & Scoring:** Immutable `(policy_code, version)` rows support `REGEX_ANY`, `KEYWORD_ANY`, and `CONDITIONAL_REQUIRED_PHRASE`. `RiskScorer` aggregates severity-weighted violation confidences in `[0, 100]` alongside frozen `policy_snapshot_json` and SHA-256 `policy_version_digest`.
- **AI Engine (`ai-engine/`):** Python 3.13 FastAPI service evaluating multi-turn intent, indirect PII/OTP extraction, and adversarial jailbreaks.

## 5. Invariants, Concurrency & Edge Conditions
- **INV-01 (No duplicates):** `uk_conversations_external_id` + `409 Conflict`.
- **INV-02 (Terminal status):** `RECEIVED → QUEUED → PROCESSING → COMPLETED/FAILED`.
- **INV-03 (Valid policy FK):** `fk_violations_policy` + snapshot membership check in `HttpContextualAiEvaluator`.
- **INV-04 (Evidence-backed violations):** DB constraint `chk_violations_evidence_non_empty` + `InvariantVerifier` exact turn-quote validation.
- **INV-05 (Fail-closed AI):** HTTP/timeout/schema errors throw `AiEvaluationException`, storing `FAILED` + `INDETERMINATE` (never `SAFE`).
- **INV-06 (Policy immutability):** Versioned rows + per-audit snapshot digest.
- **INV-07 (Recoverable failures):** `audit_jobs` retry counters, `queueDelayMs`, DLQ routing, and replay endpoints.
- **Concurrency/Edge Cases:** `afterCommit` dispatch prevents uncommitted reads; empty/malformed payloads return `400` or NACK directly to DLQ.

## 6. Empirical Benchmarks & Performance Metrics
- **Test Suites:** Backend `24/24` passed (`./mvnw test`); AI Engine `6/6` passed (`pytest`); Frontend Vite build clean.
- **14-Case Labeled & Adversarial Dataset (`dev` JAR + live `uvicorn`, Windows 8-core host):** Precision `1.00`, Recall `1.00`, F1 `1.00`, Accuracy `1.00` (`9 TP`, `5 TN`, `0 FP`, `0 FN`), `0` invariant failures, `INV-01` (`409`) and invalid (`400`) verified.
- **200-Call Concurrent Benchmark (8 workers):** `200/200` completed (`0.0%` failure) in `12.91 s` (**`15.49 calls/sec`** vs. `1.16 calls/sec` 100k/day baseline); end-to-end latency `P50 = 497.13 ms`, `P95 = 607.48 ms`, `P99 = 861.09 ms`; queue delay `P50 = 1.0 ms`, `P95 = 3.0 ms`, `P99 = 9.0 ms`.
- **5-Container Docker Compose Smoke Test:** Verified `postgres:16-alpine`, `rabbitmq:3.13`, `ai-engine`, `backend`, and `frontend` live (`sample-loan-call-001` → `QUEUED` → `COMPLETED`, `VIOLATION_DETECTED`, `riskScore = 65`).

## 7. Trade-Off Analysis & Scalability Limits
- **Trade-Offs:** Synchronous HTTP sidecar calls simplify fail-closed `INV-05` guarantees vs. a second async broker hop; storing `policy_snapshot_json` per audit trades disk space for self-contained auditability; rule+heuristic NLP favors sub-second latency over heavy LLM inference.
- **10× Scale Bottlenecks (~1M calls/day, 11.6 avg / 100+ burst calls/sec) & Remediation:** Single PostgreSQL writer, single `ai-engine` worker, and shared API/consumer JVM threads saturate first. Remediation: split stateless consumer workers from the API tier, horizontally scale `ai-engine` behind a load balancer, time-partition `audits`/`audit_events` with read replicas, and tune RabbitMQ prefetch/sharded queues.

## 8. AI Assistance Audit Log (Mandatory)
- **Tools Used:** Claude, Antigravity, ChatGPT (detailed trace in `docs/AI_AUDIT_LOG.md`).
- **AI Bug Diagnosis & Fixes:**
  1. **Spring Boot 4.2 RabbitMQ Starter Mismatch:** AI-generated `pom.xml` used `spring-boot-starter-amqp-rabbitmq` (AMQP 1.0), omitting `RabbitTemplate` and crashing `voiceguard-backend` in Docker. Diagnosed via `--debug` condition report; switched to `spring-boot-starter-rabbitmq` and updated `dev`/`test` exclusions.
  2. **HTTP/2 Upgrade Failure:** Java `HttpClient` defaulted to HTTP/2 `h2c` against Uvicorn, returning HTTP `422` (`0/200` benchmark). Pinned `HttpClient.Version.HTTP_1_1` in `HttpContextualAiEvaluator`, restoring `200/200` completion and `1.00` F1.
