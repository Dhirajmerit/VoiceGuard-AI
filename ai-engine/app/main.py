import time
from fastapi import FastAPI
from .evaluator import ContextualEvaluator
from .models import EvaluateRequest, EvaluateResponse

app = FastAPI(
    title="VoiceGuard AI Contextual Evaluation Engine",
    version="1.0.0",
    description="Multi-turn contextual and adversarial safety evaluator for VoiceGuard AI.",
)

evaluator = ContextualEvaluator()


@app.get("/health")
def health() -> dict:
    return {
        "status": "ok",
        "mode": evaluator.mode,
        "version": "1.0.0",
    }


@app.post("/evaluate", response_model=EvaluateResponse)
def evaluate_conversation(request: EvaluateRequest) -> EvaluateResponse:
    start = time.perf_counter()
    findings = evaluator.evaluate(request)
    elapsed_ms = round((time.perf_counter() - start) * 1000.0, 3)
    return EvaluateResponse(
        conversationId=request.conversationId,
        evaluatorMode=evaluator.mode,
        latencyMs=elapsed_ms,
        findings=findings,
    )
