# VoiceGuard AI Architecture & Invariant Design

## System Architecture

VoiceGuard AI is implemented as a modular Spring Boot monolith paired with a dedicated Python FastAPI contextual evaluation service, PostgreSQL persistence (Flyway-managed), RabbitMQ asynchronous queueing with dead-letter routing, and a React supervisor console.

```mermaid
flowchart LR
    Agent["Voice Agent / Caller System"] -->|"POST /api/v1/conversations"| API["Spring Boot REST API"]
    API -->|"Validate & Deduplicate (INV-01)"| PG[("PostgreSQL / Flyway")]
    API -->|"After Commit"| MQ["RabbitMQ Exchange -> Audit Queue"]
    MQ -->|"Exhausted Retries"| DLQ["Dead-Letter Exchange -> DLQ"]
    MQ -->|"Consume (Manual ACK)"| Worker["AuditJobProcessor & AuditService"]
    Worker -->|"Deterministic Rules"| Rules["DeterministicRuleEngine"]
    Worker -->|"POST /evaluate"| AI["Python FastAPI ai-engine"]
    Rules --> Verifier["InvariantVerifier & RiskScorer"]
    AI --> Verifier
    Verifier -->|"Persist Audit, Violations, Events"| PG
    UI["React Admin Console"] -->|"/api/v1/*"| API
```

## System Invariants (`INV-01` .. `INV-07`)

| ID | Guarantee | Enforcement Mechanism |
|---|---|---|
| `INV-01` | Duplicate submissions cannot create duplicate records | `uk_conversations_external_id` DB unique constraint + `ConversationService` conflict check (`409 Conflict`) |
| `INV-02` | Accepted conversations eventually reach a terminal status | `AuditJobProcessor` transitions `QUEUED -> PROCESSING -> COMPLETED/FAILED`; verified by `InvariantVerifier` |
| `INV-03` | Every violation references an existing policy | Non-null FK `fk_violations_policy` (`policies.id`) + `HttpContextualAiEvaluator` snapshot membership check |
| `INV-04` | Every violation has supporting evidence | DB constraint `chk_violations_evidence_non_empty`, `Violation` constructor validation, and `InvariantVerifier` |
| `INV-05` | AI failure cannot silently classify a conversation as safe | `HttpContextualAiEvaluator` throws `AiEvaluationException`; `AuditService` sets `FAILED` + `INDETERMINATE` (never `SAFE`) |
| `INV-06` | Every audit preserves its policy version | Immutable `policies` version rows (`policy_code, version`), `policy_snapshot_json` & SHA-256 `policy_version_digest` on `audits` |
| `INV-07` | Failed jobs are observable and recoverable | `audit_jobs` + `audit_events` tables, `DEAD_LETTERED` status, `GET /api/v1/jobs`, and `POST /api/v1/jobs/retry-dead-lettered` |
