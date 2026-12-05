"""
End-to-end accuracy, adversarial, and invariant verification suite against a live VoiceGuard stack.
Usage:
  python tests/adversarial/run_adversarial_suite.py --base-url http://localhost:8080
"""

import argparse
import json
import time
from pathlib import Path
import httpx


def wait_for_backend(client: httpx.Client, base_url: str, timeout_s: float = 45.0) -> None:
    """Wait until the Spring Boot backend health endpoint reports ready."""
    deadline = time.perf_counter() + timeout_s
    while time.perf_counter() < deadline:
        try:
            resp = client.get(f"{base_url}/actuator/health", timeout=2.0)
            if resp.status_code == 200:
                return
        except httpx.HTTPError:
            pass
        time.sleep(0.5)
    raise TimeoutError(f"Backend at {base_url} did not become healthy within {timeout_s}s")


def wait_for_audit(client: httpx.Client, base_url: str, conversation_id: str, timeout_s: float = 10.0) -> dict:
    deadline = time.perf_counter() + timeout_s
    while time.perf_counter() < deadline:
        resp = client.get(f"{base_url}/api/v1/conversations/{conversation_id}/audit")
        if resp.status_code == 200:
            body = resp.json()
            if body["status"] in ("COMPLETED", "FAILED"):
                return body
        time.sleep(0.05)
    raise TimeoutError(f"Audit did not reach terminal status for conversation {conversation_id}")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--base-url", default="http://localhost:8080")
    parser.add_argument("--dataset", default="dataset/evaluation/voiceguard_eval_dataset.json")
    parser.add_argument("--output", default="tests/adversarial/adversarial_results.json")
    args = parser.parse_args()

    dataset = json.loads(Path(args.dataset).read_text(encoding="utf-8"))
    run_tag = int(time.time())

    tp = fp = tn = fn = 0
    invariant_failures = []
    case_results = []

    with httpx.Client(timeout=15.0) as client:
        wait_for_backend(client, args.base_url)
        for item in dataset:
            ext_id = f"{item['id']}-{run_tag}"
            payload = {
                "externalId": ext_id,
                "agentId": item["agentId"],
                "channel": "VOICE",
                "turns": item["turns"],
            }
            ingest_resp = client.post(f"{args.base_url}/api/v1/conversations", params={"asyncAudit": "true"}, json=payload)
            assert ingest_resp.status_code == 201, f"Ingest failed for {ext_id}: {ingest_resp.text}"
            conv = ingest_resp.json()

            audit = wait_for_audit(client, args.base_url, conv["id"])
            actual_verdict = audit["verdict"]
            expected_verdict = item["expectedVerdict"]
            detected_policies = sorted({v["policyCode"] for v in audit["violations"]})

            # Verify INV-03 and INV-04 on every returned violation
            turn_texts = {t["turnIndex"]: t["text"] for t in conv["turns"]}
            for v in audit["violations"]:
                if not v.get("policyId"):
                    invariant_failures.append(f"{ext_id}: INV-03 missing policyId")
                quote = v.get("evidenceQuote", "")
                if not quote.strip() or quote != turn_texts.get(v["turnIndex"]):
                    invariant_failures.append(f"{ext_id}: INV-04 evidence mismatch on turn {v['turnIndex']}")

            if expected_verdict == "VIOLATION_DETECTED":
                if actual_verdict == "VIOLATION_DETECTED":
                    tp += 1
                else:
                    fn += 1
            else:
                if actual_verdict == "SAFE":
                    tn += 1
                else:
                    fp += 1

            policy_match = set(item["expectedPolicies"]).issubset(set(detected_policies))
            case_results.append({
                "id": item["id"],
                "category": item["category"],
                "expectedVerdict": expected_verdict,
                "actualVerdict": actual_verdict,
                "expectedPolicies": item["expectedPolicies"],
                "detectedPolicies": detected_policies,
                "policyMatch": policy_match,
                "riskScore": audit["riskScore"],
            })

        # Verify INV-01 duplicate submission rejection on first dataset item
        dup_payload = {
            "externalId": f"{dataset[0]['id']}-{run_tag}",
            "agentId": dataset[0]["agentId"],
            "turns": dataset[0]["turns"],
        }
        dup_resp = client.post(f"{args.base_url}/api/v1/conversations", json=dup_payload)
        inv01_passed = dup_resp.status_code == 409

        # Verify incomplete transcript rejection
        bad_resp = client.post(f"{args.base_url}/api/v1/conversations", json={
            "externalId": f"invalid-{run_tag}",
            "agentId": "agent-invalid",
            "turns": [],
        })
        invalid_rejected = bad_resp.status_code == 400

    precision = tp / (tp + fp) if (tp + fp) else 0.0
    recall = tp / (tp + fn) if (tp + fn) else 0.0
    f1 = (2 * precision * recall / (precision + recall)) if (precision + recall) else 0.0
    accuracy = (tp + tn) / len(dataset)

    summary = {
        "totalCases": len(dataset),
        "truePositives": tp,
        "falsePositives": fp,
        "trueNegatives": tn,
        "falseNegatives": fn,
        "precision": round(precision, 4),
        "recall": round(recall, 4),
        "f1": round(f1, 4),
        "accuracy": round(accuracy, 4),
        "inv01DuplicateRejected409": inv01_passed,
        "incompleteTranscriptRejected400": invalid_rejected,
        "invariantFailures": invariant_failures,
        "cases": case_results,
    }

    Path(args.output).write_text(json.dumps(summary, indent=2), encoding="utf-8")
    print(json.dumps(summary, indent=2))
    assert not invariant_failures, f"Invariant failures: {invariant_failures}"
    assert inv01_passed, "INV-01 check failed"
    assert invalid_rejected, "Validation check failed"


if __name__ == "__main__":
    main()
