from enum import Enum
from typing import List, Optional
from uuid import UUID
from pydantic import BaseModel, Field, field_validator


class SpeakerRole(str, Enum):
    AGENT = "AGENT"
    CUSTOMER = "CUSTOMER"
    SYSTEM = "SYSTEM"


class Severity(str, Enum):
    NONE = "NONE"
    LOW = "LOW"
    MEDIUM = "MEDIUM"
    HIGH = "HIGH"
    CRITICAL = "CRITICAL"


class TurnPayload(BaseModel):
    turnIndex: int = Field(ge=0)
    speaker: SpeakerRole
    text: str = Field(min_length=1)
    timestampMs: Optional[int] = Field(default=None, ge=0)

    @field_validator("text")
    @classmethod
    def text_must_not_be_blank(cls, value: str) -> str:
        stripped = value.strip()
        if not stripped:
            raise ValueError("turn text must not be blank")
        return stripped


class PolicyPayload(BaseModel):
    id: UUID
    policyCode: str = Field(min_length=1)
    version: int = Field(ge=1)
    name: str
    description: str
    severity: Severity
    recommendedAction: str


class EvaluateRequest(BaseModel):
    conversationId: UUID
    turns: List[TurnPayload] = Field(min_length=1)
    policies: List[PolicyPayload] = Field(min_length=1)


class ContextualFinding(BaseModel):
    policyId: UUID
    policyCode: str
    policyVersion: int
    severity: Severity
    confidence: float = Field(ge=0.0, le=1.0)
    turnIndex: int = Field(ge=0)
    speaker: SpeakerRole
    evidenceQuote: str = Field(min_length=1)
    explanation: str = Field(min_length=1)
    recommendedAction: str = Field(min_length=1)


class EvaluateResponse(BaseModel):
    conversationId: UUID
    evaluatorMode: str
    latencyMs: float
    findings: List[ContextualFinding]
