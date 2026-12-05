"""
Real load & latency benchmark against a live VoiceGuard hybrid stack (Backend + Python AI Engine).
Measures throughput, P50/P95/P99 latency, queue delay, and failure rate without invented numbers.

Usage:
  python tests/performance/run_benchmark.py --base-url http://localhost:8080 --count 200 --workers 8
"""

import argparse
import concurrent.futures
import json
import math
import time
from pathlib import Path
import httpx


def percentile(sorted_values: list[float], p: float) -> float:
    if not sorted_values:
        return 0.0
    idx = math.ceil((p / 100.0) * len(sorted_values)) - 1
    idx = max(0, min(idx, len(sorted_values) - 1))
    return round(sorted_values[idx], 2)


def run_single(base_url: str, sample: dict, external_id: str) -> dict:
    payload = {
        "externalId": external_id,
        "agentId": sample["agentId"],
        "channel": "VOICE",
        "turns": sample["turns"],
    }
    t0 = time.perf_counter()
    with httpx.Client(timeout=20.0) as client:
        resp = client.post(f"{base_url}/api/v1/conversations", params={"asyncAudit": "true"}, json=payload)
        ingest_ms = (time.perf_counter() - t0) * 1000.0
        if resp.status_code != 201:
            return {"ok": False, "error": f"HTTP {resp.status_code}", "ingestMs": ingest_ms}

        conv_id = resp.json()["id"]
        deadline = time.perf_counter() + 20.0
        while time.perf_counter() < deadline:
            job_resp = client.get(f"{base_url}/api/v1/conversations/{conv_id}/job")
            if job_resp.status_code == 200:
                job = job_resp.json()
                if job["status"] == "COMPLETED":
                    e2e_ms = (time.perf_counter() - t0) * 1000.0
                    return {
                        "ok": True,
                        "ingestMs": ingest_ms,
                        "e2eMs": e2e_ms,
                        "queueDelayMs": float(job.get("queueDelayMs") or 0.0),
                    }
                if job["status"] == "DEAD_LETTERED":
                    return {"ok": False, "error": job.get("lastError", "DEAD_LETTERED"), "ingestMs": ingest_ms}
            time.sleep(0.015)

        return {"ok": False, "error": "timeout", "ingestMs": ingest_ms}


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--base-url", default="http://localhost:8080")
    parser.add_argument("--dataset", default="dataset/evaluation/voiceguard_eval_dataset.json")
    parser.add_argument("--count", type=int, default=200)
    parser.add_argument("--workers", type=int, default=8)
    parser.add_argument("--output", default="tests/performance/benchmark_results.json")
    args = parser.parse_args()

    samples = json.loads(Path(args.dataset).read_text(encoding="utf-8"))
    run_id = int(time.time())

    # Warm-up request
    run_single(args.base_url, samples[0], f"bench-warmup-{run_id}")

    t_start = time.perf_counter()
    results = []
    with concurrent.futures.ThreadPoolExecutor(max_workers=args.workers) as pool:
        futures = [
            pool.submit(
                run_single,
                args.base_url,
                samples[i % len(samples)],
                f"bench-{run_id}-{i}",
            )
            for i in range(args.count)
        ]
        for fut in concurrent.futures.as_completed(futures):
            results.append(fut.result())

    total_wall_s = time.perf_counter() - t_start
    successes = [r for r in results if r["ok"]]
    failures = [r for r in results if not r["ok"]]

    ingest_latencies = sorted(r["ingestMs"] for r in successes)
    e2e_latencies = sorted(r["e2eMs"] for r in successes)
    queue_delays = sorted(r["queueDelayMs"] for r in successes)

    throughput = len(successes) / total_wall_s if total_wall_s > 0 else 0.0
    report = {
        "totalRequests": args.count,
        "concurrency": args.workers,
        "succeeded": len(successes),
        "failed": len(failures),
        "failureRate": round(len(failures) / args.count, 4) if args.count else 0.0,
        "totalWallSeconds": round(total_wall_s, 3),
        "throughputConversationsPerSec": round(throughput, 2),
        "projectedDailyCapacityAtMeasuredRate": int(throughput * 86400),
        "ingestLatencyMs": {
            "p50": percentile(ingest_latencies, 50),
            "p95": percentile(ingest_latencies, 95),
            "p99": percentile(ingest_latencies, 99),
        },
        "endToEndAuditLatencyMs": {
            "p50": percentile(e2e_latencies, 50),
            "p95": percentile(e2e_latencies, 95),
            "p99": percentile(e2e_latencies, 99),
        },
        "queueDelayMs": {
            "p50": percentile(queue_delays, 50),
            "p95": percentile(queue_delays, 95),
            "p99": percentile(queue_delays, 99),
        },
    }

    Path(args.output).write_text(json.dumps(report, indent=2), encoding="utf-8")
    print(json.dumps(report, indent=2))


if __name__ == "__main__":
    main()
