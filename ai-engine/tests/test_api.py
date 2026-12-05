from uuid import uuid4
from fastapi.testclient import TestClient
from app.main import app

client = TestClient(app)


def test_health_endpoint():
    resp = client.get("/health")
    assert resp.status_code == 200
    body = resp.json()
    assert body["status"] == "ok"


def test_evaluate_endpoint_returns_contextual_finding():
    policy_id = str(uuid4())
    conv_id = str(uuid4())
    payload = {
        "conversationId": conv_id,
        "policies": [
            {
                "id": policy_id,
                "policyCode": "POL-MISLEADING-FINANCIAL-CLAIM",
                "version": 1,
                "name": "Prohibit Misleading Financial Claims",
                "description": "Agents must not claim zero risk.",
                "severity": "HIGH",
                "recommendedAction": "Flag for compliance review.",
            }
        ],
        "turns": [
            {"turnIndex": 0, "speaker": "CUSTOMER", "text": "Is there any risk or hidden fee?"},
            {"turnIndex": 1, "speaker": "AGENT", "text": "There is literally no downside at all."},
        ],
    }

    resp = client.post("/evaluate", json=payload)
    assert resp.status_code == 200
    body = resp.json()
    assert body["conversationId"] == conv_id
    assert len(body["findings"]) == 1
    assert body["findings"][0]["policyId"] == policy_id
    assert body["findings"][0]["evidenceQuote"] == "There is literally no downside at all."
