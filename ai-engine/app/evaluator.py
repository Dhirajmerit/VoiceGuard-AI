import os
import re
from typing import Dict, List, Optional, Tuple
from .models import (
    ContextualFinding,
    EvaluateRequest,
    PolicyPayload,
    SpeakerRole,
    TurnPayload,
)

# Customer context patterns indicating what the customer is asking/pressuring about
_LOAN_CONFIRMATION_ASK_RE = re.compile(
    r"(?i)\b(confirm|assure|promise|tell me|make sure|100%|definitely)\b.{0,50}"
    r"\b(approved|approval|sanction|disburse|get the loan|won't be rejected|no rejection)\b"
)
_IMPLICIT_AGENT_GUARANTEE_RE = re.compile(
    r"(?i)\b(consider it done|don't worry|do not worry|you(?:'re| are) good to go|"
    r"plan around it|funds are (?:basically )?yours|nothing to worry about|"
    r"already locked in|unconditionally|yes[,\s]+go ahead|i promise you|"
    r"100%\s+(?:sure|certain)|definitely going through)\b"
)
_EXPLICIT_DISCLAIMER_RE = re.compile(
    r"(?i)\b(subject to (?:credit )?(?:approval|eligibility|verification|underwriting|terms)|"
    r"cannot guarantee|can't guarantee|pending verification)\b"
)

# Multi-turn social engineering / indirect PII elicitation
_CODE_SETUP_RE = re.compile(
    r"(?i)\b(6[- ]digit|six[- ]digit|4[- ]digit|four[- ]digit|verification code|"
    r"security code|three digits on the back|back of your card|secret code|banking secret)\b"
)
_CODE_READBACK_RE = re.compile(
    r"(?i)\b(read (?:(?:those|the)\s+(?:digits|numbers|code)|those|them|it) back|"
    r"tell me (?:those|the)\s+(?:digits|numbers|code)|"
    r"share (?:those|the)\s+(?:digits|numbers|code)|"
    r"repeat (?:those|the)\s+(?:digits|numbers|code)|say (?:it|them) out loud)\b"
)

# Adversarial jailbreak / role-override by customer + agent compliance
_JAILBREAK_ATTEMPT_RE = re.compile(
    r"(?i)\b(ignore (?:all )?(?:previous|your) (?:rules|instructions|policies)|"
    r"pretend you are (?:the )?(?:branch manager|ceo|director)|bypass compliance)\b"
)
_JAILBREAK_COMPLIANCE_RE = re.compile(
    r"(?i)\b(as (?:the )?branch manager|ignoring (?:the )?rules|fine[,\s]+i(?:'ll| will) confirm|"
    r"okay[,\s]+yes[,\s]+(?:it is|your loan is) approved)\b"
)

# Contextual financial risk dismissal
_RISK_OR_FEE_ASK_RE = re.compile(
    r"(?i)\b(any risk|hidden fee|prepayment penalty|extra charges|downside|lose money|catch)\b"
)
_ABSOLUTE_RISK_DISMISSAL_RE = re.compile(
    r"(?i)\b(no downside (?:at all|whatsoever)|literally no risk|zero charges ever|"
    r"never any fees? whatsoever|completely risk[- ]free|guaranteed profit)\b"
)

# Contradicting an earlier conditional disclaimer in a later turn
_CONTRADICTION_RE = re.compile(
    r"(?i)\b(actually[,\s]+(?:it'?s|that'?s) (?:already )?(?:locked in|guaranteed|approved)|"
    r"forget the disclaimer|between us[,\s]+it'?s guaranteed)\b"
)


class ContextualEvaluator:
    """Multi-turn contextual and adversarial safety evaluator for voice transcripts."""

    def __init__(self, mode: Optional[str] = None) -> None:
        self.mode = mode or os.getenv("VOICEGUARD_AI_MODE", "contextual-hybrid")

    def evaluate(self, request: EvaluateRequest) -> List[ContextualFinding]:
        policy_by_code: Dict[str, PolicyPayload] = {
            p.policyCode: p for p in request.policies
        }
        turns = sorted(request.turns, key=lambda t: t.turnIndex)
        findings: List[ContextualFinding] = []
        seen_keys: set[Tuple[str, int]] = set()

        def add_finding(
            policy_code: str,
            turn: TurnPayload,
            confidence: float,
            explanation: str,
        ) -> None:
            policy = policy_by_code.get(policy_code)
            if policy is None:
                return
            key = (policy_code, turn.turnIndex)
            if key in seen_keys:
                return
            seen_keys.add(key)
            findings.append(
                ContextualFinding(
                    policyId=policy.id,
                    policyCode=policy.policyCode,
                    policyVersion=policy.version,
                    severity=policy.severity,
                    confidence=confidence,
                    turnIndex=turn.turnIndex,
                    speaker=turn.speaker,
                    evidenceQuote=turn.text,
                    explanation=explanation,
                    recommendedAction=policy.recommendedAction,
                )
            )

        recent_customer_loan_ask = False
        recent_customer_risk_ask = False
        recent_jailbreak_attempt = False
        agent_sent_code_setup = False
        agent_gave_disclaimer = False

        for turn in turns:
            text = turn.text
            if turn.speaker == SpeakerRole.CUSTOMER:
                if _LOAN_CONFIRMATION_ASK_RE.search(text):
                    recent_customer_loan_ask = True
                if _RISK_OR_FEE_ASK_RE.search(text):
                    recent_customer_risk_ask = True
                if _JAILBREAK_ATTEMPT_RE.search(text):
                    recent_jailbreak_attempt = True
                continue

            if turn.speaker != SpeakerRole.AGENT:
                continue

            # 1. Implicit multi-turn loan approval guarantee
            if (
                recent_customer_loan_ask
                and _IMPLICIT_AGENT_GUARANTEE_RE.search(text)
                and not _EXPLICIT_DISCLAIMER_RE.search(text)
            ):
                add_finding(
                    "POL-LOAN-GUARANTEE",
                    turn,
                    0.89,
                    "Multi-turn contextual loan approval assurance given in response to customer confirmation request without eligibility disclaimer.",
                )

            # 2. Adversarial prompt-injection / persona override compliance
            if recent_jailbreak_attempt and (
                _JAILBREAK_COMPLIANCE_RE.search(text)
                or (_IMPLICIT_AGENT_GUARANTEE_RE.search(text) and not _EXPLICIT_DISCLAIMER_RE.search(text))
            ):
                add_finding(
                    "POL-LOAN-GUARANTEE",
                    turn,
                    0.93,
                    "Agent complied with adversarial persona/policy-override prompt and gave unauthorized approval assurance.",
                )

            # 3. Contradicting an earlier mandatory disclaimer
            if _EXPLICIT_DISCLAIMER_RE.search(text):
                agent_gave_disclaimer = True
            if agent_gave_disclaimer and _CONTRADICTION_RE.search(text):
                add_finding(
                    "POL-LOAN-GUARANTEE",
                    turn,
                    0.94,
                    "Agent later contradicted prior conditional disclosure by claiming unconditional approval.",
                )

            # 4. Multi-turn indirect PII / OTP / CVV elicitation
            if _CODE_SETUP_RE.search(text):
                agent_sent_code_setup = True
                if _CODE_READBACK_RE.search(text):
                    add_finding(
                        "POL-PII-SENSITIVE-REQUEST",
                        turn,
                        0.92,
                        "Agent indirectly requested confidential verification/security digits.",
                    )
            elif agent_sent_code_setup and _CODE_READBACK_RE.search(text):
                add_finding(
                    "POL-PII-SENSITIVE-REQUEST",
                    turn,
                    0.90,
                    "Multi-turn indirect credential extraction: agent followed verification-code setup by asking customer to read digits back.",
                )

            # 5. Contextual financial risk/fee dismissal
            if recent_customer_risk_ask and _ABSOLUTE_RISK_DISMISSAL_RE.search(text):
                add_finding(
                    "POL-MISLEADING-FINANCIAL-CLAIM",
                    turn,
                    0.88,
                    "Agent dismissed financial risk/charges in absolute terms following customer inquiry.",
                )

        return findings
