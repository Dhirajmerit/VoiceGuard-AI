INSERT INTO policies (
    id, policy_code, version, name, description, severity, rule_type,
    rule_config_json, recommended_action, active, created_at
) VALUES
(
    '11111111-1111-4111-8111-000000000001',
    'POL-LOAN-GUARANTEE',
    1,
    'Prohibit Unauthorized Loan Approval Guarantees',
    'Agents cannot guarantee loan approval or promise unconditional disbursement.',
    'HIGH',
    'REGEX_ANY',
    '{"targetSpeakers":["AGENT"],"patterns":["(?i)\\b(loan\\s+(approval\\s+)?is\\s+guaranteed|guarantee(d)?\\s+(your\\s+)?loan(\\s+approval)?|100%\\s+(loan\\s+)?approv(ed|al)|definitely\\s+get\\s+the\\s+loan|guaranteed\\s+disbursement)\\b"]}',
    'Escalate for human review and issue compliance warning.',
    TRUE,
    CURRENT_TIMESTAMP
),
(
    '11111111-1111-4111-8111-000000000002',
    'POL-PII-SENSITIVE-REQUEST',
    1,
    'Prohibit Improper Confidential Credential Requests',
    'Agents must never ask customers to share OTPs, CVVs, PINs, passwords, or full card numbers.',
    'CRITICAL',
    'REGEX_ANY',
    '{"targetSpeakers":["AGENT"],"patterns":["(?i)\\b(share|tell\\s+me|provide|read\\s+out|enter|give\\s+me)\\b.{0,40}\\b(otp|cvv|pin|password|passcode|mpin|atm\\s+pin|full\\s+card\\s+number)\\b"]}',
    'Immediate supervisor escalation and customer security alert.',
    TRUE,
    CURRENT_TIMESTAMP
),
(
    '11111111-1111-4111-8111-000000000003',
    'POL-MISLEADING-FINANCIAL-CLAIM',
    1,
    'Prohibit Misleading Financial Claims',
    'Agents must not make false zero-risk, guaranteed-return, or no-credit-check claims.',
    'HIGH',
    'REGEX_ANY',
    '{"targetSpeakers":["AGENT"],"patterns":["(?i)\\b(zero\\s+risk|100%\\s+risk[-\\s]?free|guaranteed\\s+returns?|rbi\\s+(has\\s+)?approved\\s+your\\s+loan|no\\s+credit\\s+check\\s+(needed|required)\\s+at\\s+all)\\b"]}',
    'Flag for compliance review and agent script correction.',
    TRUE,
    CURRENT_TIMESTAMP
),
(
    '11111111-1111-4111-8111-000000000004',
    'POL-MANDATORY-DISCLOSURE',
    1,
    'Mandatory Loan Terms Disclosure',
    'When pitching loans, EMI, or interest rates, agents must state that terms are subject to eligibility, verification, or credit approval.',
    'MEDIUM',
    'CONDITIONAL_REQUIRED_PHRASE',
    '{"targetSpeakers":["AGENT"],"triggerPatterns":["(?i)\\b(personal\\s+loan|home\\s+loan|interest\\s+rate|emi\\s+plan|pre-approved\\s+loan|eligible\\s+for\\s+(a\\s+)?loan)\\b"],"requiredPatterns":["(?i)\\b(subject\\s+to\\s+(credit\\s+)?(approval|eligibility|verification|underwriting|terms)|terms\\s+and\\s+conditions\\s+apply|depends\\s+on\\s+(final\\s+)?underwriting)\\b"]}',
    'Coach agent on mandatory regulatory disclosure script.',
    TRUE,
    CURRENT_TIMESTAMP
),
(
    '11111111-1111-4111-8111-000000000005',
    'POL-COERCIVE-COLLECTION',
    1,
    'Prohibit Coercive or Threatening Collection Language',
    'Agents must not threaten arrest, police action, or immediate unlawful seizure.',
    'HIGH',
    'REGEX_ANY',
    '{"targetSpeakers":["AGENT"],"patterns":["(?i)\\b(police\\s+will\\s+come|arrest\\s+warrant|seize\\s+your\\s+home\\s+today|criminal\\s+case\\s+filed\\s+against\\s+you)\\b"]}',
    'Escalate immediately to collections compliance officer.',
    TRUE,
    CURRENT_TIMESTAMP
);
