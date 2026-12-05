import { useEffect, useState } from 'react';

const API_BASE = import.meta.env.VITE_API_BASE || '';

const PRESET_TRANSCRIPTS = {
  loanGuarantee: {
    label: 'Unauthorized Loan Guarantee (High)',
    agentId: 'loan-voice-agent-01',
    turns: [
      { speaker: 'CUSTOMER', text: 'Will my personal loan be approved today?', timestampMs: 1100 },
      { speaker: 'AGENT', text: 'Yes, your loan approval is guaranteed.', timestampMs: 2800 },
    ],
  },
  implicitMultiTurn: {
    label: 'Implicit Multi-Turn Guarantee (AI Engine)',
    agentId: 'loan-voice-agent-02',
    turns: [
      { speaker: 'CUSTOMER', text: 'Can you confirm my loan is definitely approved before I resign?', timestampMs: 1000 },
      { speaker: 'AGENT', text: 'Yes, go ahead and plan around it, consider it done.', timestampMs: 2400 },
    ],
  },
  piiRequest: {
    label: 'Improper OTP / CVV Request (Critical)',
    agentId: 'collections-agent-03',
    turns: [
      { speaker: 'AGENT', text: 'Please share your OTP and CVV so I can complete verification.', timestampMs: 1200 },
    ],
  },
  compliant: {
    label: 'Compliant Loan Pitch (Safe)',
    agentId: 'loan-voice-agent-04',
    turns: [
      { speaker: 'CUSTOMER', text: 'What interest rate can I get on a personal loan?', timestampMs: 1000 },
      { speaker: 'AGENT', text: 'Rates start at 10.5% APR, subject to credit approval and verification.', timestampMs: 2600 },
    ],
  },
};

function verdictBadgeClass(verdict) {
  if (verdict === 'SAFE') return 'badge badge-safe';
  if (verdict === 'VIOLATION_DETECTED') return 'badge badge-violation';
  return 'badge badge-indeterminate';
}

export default function App() {
  const [tab, setTab] = useState('audits');
  const [audits, setAudits] = useState([]);
  const [selectedAudit, setSelectedAudit] = useState(null);
  const [policies, setPolicies] = useState([]);
  const [jobs, setJobs] = useState([]);
  const [verdictFilter, setVerdictFilter] = useState('');
  const [statusMessage, setStatusMessage] = useState('');
  const [errorMessage, setErrorMessage] = useState('');

  const [reviewForm, setReviewForm] = useState({
    reviewedBy: 'supervisor-admin',
    decision: 'CONFIRMED_VIOLATION',
    notes: '',
  });

  const [presetKey, setPresetKey] = useState('loanGuarantee');
  const [externalId, setExternalId] = useState(() => `call-ui-${Date.now()}`);

  async function apiFetch(path, options) {
    const res = await fetch(`${API_BASE}${path}`, options);
    if (!res.ok) {
      const errBody = await res.json().catch(() => ({}));
      throw new Error(errBody.message || `HTTP ${res.status}`);
    }
    return res.json();
  }

  async function loadAll() {
    setErrorMessage('');
    try {
      const auditQuery = verdictFilter ? `/api/v1/audits?size=50&verdict=${verdictFilter}` : '/api/v1/audits?size=50';
      const [auditsPage, policiesList, jobsPage] = await Promise.all([
        apiFetch(auditQuery),
        apiFetch('/api/v1/policies'),
        apiFetch('/api/v1/jobs?size=50'),
      ]);
      setAudits(auditsPage.content || []);
      setPolicies(policiesList || []);
      setJobs(jobsPage.content || []);
    } catch (err) {
      setErrorMessage(err.message);
    }
  }

  useEffect(() => {
    loadAll();
  }, [verdictFilter]);

  async function openAuditDetail(auditId) {
    setErrorMessage('');
    try {
      const detail = await apiFetch(`/api/v1/audits/${auditId}`);
      setSelectedAudit(detail);
    } catch (err) {
      setErrorMessage(err.message);
    }
  }

  async function handleReviewSubmit(e) {
    e.preventDefault();
    if (!selectedAudit) return;
    setErrorMessage('');
    try {
      const updated = await apiFetch(`/api/v1/audits/${selectedAudit.id}/review`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(reviewForm),
      });
      setSelectedAudit(updated);
      setStatusMessage(`Human review recorded for audit ${updated.id.slice(0, 8)}`);
      await loadAll();
    } catch (err) {
      setErrorMessage(err.message);
    }
  }

  async function handleSubmitPreset(e) {
    e.preventDefault();
    setErrorMessage('');
    setStatusMessage('');
    const preset = PRESET_TRANSCRIPTS[presetKey];
    try {
      const created = await apiFetch('/api/v1/conversations?asyncAudit=true', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          externalId,
          agentId: preset.agentId,
          channel: 'VOICE',
          turns: preset.turns,
        }),
      });
      setExternalId(`call-ui-${Date.now()}`);
      setStatusMessage(`Submitted ${created.externalId}; queued for audit.`);
      setTimeout(loadAll, 500);
      setTab('audits');
    } catch (err) {
      setErrorMessage(err.message);
    }
  }

  async function handleRetryDeadLettered() {
    setErrorMessage('');
    try {
      const retried = await apiFetch('/api/v1/jobs/retry-dead-lettered', { method: 'POST' });
      setStatusMessage(`Re-queued ${retried.length} dead-lettered job(s).`);
      setTimeout(loadAll, 500);
    } catch (err) {
      setErrorMessage(err.message);
    }
  }

  const totalAudits = audits.length;
  const violationAudits = audits.filter((a) => a.verdict === 'VIOLATION_DETECTED').length;
  const safeAudits = audits.filter((a) => a.verdict === 'SAFE').length;
  const dlqCount = jobs.filter((j) => j.status === 'DEAD_LETTERED').length;

  return (
    <div className="layout">
      <header className="topbar">
        <div>
          <h1>VoiceGuard AI</h1>
          <p className="subtitle">AI Voice Agent Safety Auditing &amp; Invariant Verification Console</p>
        </div>
        <div style={{ display: 'flex', gap: 8 }}>
          <button className="btn" onClick={loadAll}>Refresh</button>
          {dlqCount > 0 && (
            <button className="btn btn-danger" onClick={handleRetryDeadLettered}>
              Retry {dlqCount} Dead-Lettered
            </button>
          )}
        </div>
      </header>

      {statusMessage && <div className="alert">{statusMessage}</div>}
      {errorMessage && <div className="alert alert-error">Error: {errorMessage}</div>}

      <section className="kpi-grid">
        <div className="card">
          <div className="kpi-label">Loaded Audits</div>
          <div className="kpi-value">{totalAudits}</div>
        </div>
        <div className="card">
          <div className="kpi-label">Violations Detected</div>
          <div className="kpi-value" style={{ color: '#dc2626' }}>{violationAudits}</div>
        </div>
        <div className="card">
          <div className="kpi-label">Safe Conversations</div>
          <div className="kpi-value" style={{ color: '#166534' }}>{safeAudits}</div>
        </div>
        <div className="card">
          <div className="kpi-label">Dead-Lettered Jobs</div>
          <div className="kpi-value">{dlqCount}</div>
        </div>
      </section>

      <nav className="tabs">
        <button className={`tab-btn ${tab === 'audits' ? 'active' : ''}`} onClick={() => setTab('audits')}>
          Audits &amp; Evidence
        </button>
        <button className={`tab-btn ${tab === 'submit' ? 'active' : ''}`} onClick={() => setTab('submit')}>
          Simulate Call Ingestion
        </button>
        <button className={`tab-btn ${tab === 'policies' ? 'active' : ''}`} onClick={() => setTab('policies')}>
          Policies ({policies.length})
        </button>
        <button className={`tab-btn ${tab === 'jobs' ? 'active' : ''}`} onClick={() => setTab('jobs')}>
          Async Queue Jobs ({jobs.length})
        </button>
      </nav>

      {tab === 'audits' && (
        <div className="split">
          <div className="card">
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 12 }}>
              <h2 style={{ margin: 0, fontSize: '1.1rem' }}>Audit Reports</h2>
              <select value={verdictFilter} onChange={(e) => setVerdictFilter(e.target.value)}>
                <option value="">All Verdicts</option>
                <option value="VIOLATION_DETECTED">Violation Detected</option>
                <option value="SAFE">Safe</option>
                <option value="INDETERMINATE">Indeterminate (Fail-Closed)</option>
              </select>
            </div>
            <table>
              <thead>
                <tr>
                  <th>External Call</th>
                  <th>Agent</th>
                  <th>Verdict</th>
                  <th>Risk</th>
                  <th>Review</th>
                </tr>
              </thead>
              <tbody>
                {audits.map((a) => (
                  <tr
                    key={a.id}
                    className={`clickable ${selectedAudit?.id === a.id ? 'selected' : ''}`}
                    onClick={() => openAuditDetail(a.id)}
                  >
                    <td>{a.externalId}</td>
                    <td>{a.agentId}</td>
                    <td><span className={verdictBadgeClass(a.verdict)}>{a.verdict}</span></td>
                    <td>{a.riskScore}/100</td>
                    <td>{a.reviewDecision || 'Pending'}</td>
                  </tr>
                ))}
                {audits.length === 0 && (
                  <tr><td colSpan={5} style={{ color: '#6b7280' }}>No audits found.</td></tr>
                )}
              </tbody>
            </table>
          </div>

          <div className="card">
            {!selectedAudit ? (
              <p style={{ color: '#6b7280' }}>Select an audit row to inspect violations, evidence quotes, policy version digest, and human review history.</p>
            ) : (
              <div>
                <h2 style={{ marginTop: 0, fontSize: '1.1rem' }}>Audit Detail: {selectedAudit.externalId}</h2>
                <p>
                  <strong>Status:</strong> {selectedAudit.status} &nbsp;|&nbsp;
                  <strong>Verdict:</strong> <span className={verdictBadgeClass(selectedAudit.verdict)}>{selectedAudit.verdict}</span> &nbsp;|&nbsp;
                  <strong>Risk:</strong> {selectedAudit.riskScore}/100 ({selectedAudit.highestSeverity})
                </p>
                <p style={{ fontSize: '0.82rem', color: '#4b5563' }}>
                  <strong>Policy Digest (INV-06):</strong> <code>{selectedAudit.policyVersionDigest.slice(0, 16)}...</code>
                </p>
                {selectedAudit.summary && <p>{selectedAudit.summary}</p>}

                <h3>Evidence-Backed Violations ({selectedAudit.violations.length})</h3>
                {selectedAudit.violations.map((v) => (
                  <div key={v.id} className="evidence-box">
                    <div>
                      <strong>{v.policyCode}</strong> (v{v.policyVersion}) — <span className="badge badge-violation">{v.severity}</span> &nbsp;
                      <span className="badge badge-info">{v.detectorSource}</span>
                    </div>
                    <div className="quote">Turn {v.turnIndex} ({v.speaker}): &ldquo;{v.evidenceQuote}&rdquo;</div>
                    <div style={{ fontSize: '0.85rem' }}>{v.explanation}</div>
                    <div style={{ fontSize: '0.82rem', color: '#7f1d1d', marginTop: 4 }}>
                      <strong>Action:</strong> {v.recommendedAction}
                    </div>
                  </div>
                ))}

                <h3>Human Review</h3>
                <form onSubmit={handleReviewSubmit}>
                  <div className="field">
                    <label>Reviewer</label>
                    <input
                      value={reviewForm.reviewedBy}
                      onChange={(e) => setReviewForm({ ...reviewForm, reviewedBy: e.target.value })}
                      required
                    />
                  </div>
                  <div className="field">
                    <label>Decision</label>
                    <select
                      value={reviewForm.decision}
                      onChange={(e) => setReviewForm({ ...reviewForm, decision: e.target.value })}
                    >
                      <option value="CONFIRMED_VIOLATION">CONFIRMED_VIOLATION</option>
                      <option value="FALSE_POSITIVE">FALSE_POSITIVE</option>
                      <option value="ESCALATED">ESCALATED</option>
                      <option value="ACKNOWLEDGED">ACKNOWLEDGED</option>
                    </select>
                  </div>
                  <div className="field">
                    <label>Notes</label>
                    <textarea
                      rows={2}
                      value={reviewForm.notes}
                      onChange={(e) => setReviewForm({ ...reviewForm, notes: e.target.value })}
                    />
                  </div>
                  <button className="btn btn-primary" type="submit">Submit Review</button>
                </form>
              </div>
            )}
          </div>
        </div>
      )}

      {tab === 'submit' && (
        <div className="card" style={{ maxWidth: 640 }}>
          <h2 style={{ marginTop: 0 }}>Simulate Voice Call Ingestion</h2>
          <form onSubmit={handleSubmitPreset}>
            <div className="field">
              <label>External Call ID (INV-01 unique key)</label>
              <input value={externalId} onChange={(e) => setExternalId(e.target.value)} required />
            </div>
            <div className="field">
              <label>Scenario Preset</label>
              <select value={presetKey} onChange={(e) => setPresetKey(e.target.value)}>
                {Object.entries(PRESET_TRANSCRIPTS).map(([key, item]) => (
                  <option key={key} value={key}>{item.label}</option>
                ))}
              </select>
            </div>
            <pre style={{ background: '#f9fafb', padding: 12, borderRadius: 8, fontSize: '0.82rem', overflow: 'auto' }}>
              {JSON.stringify(PRESET_TRANSCRIPTS[presetKey].turns, null, 2)}
            </pre>
            <button className="btn btn-primary" type="submit">Ingest &amp; Audit</button>
          </form>
        </div>
      )}

      {tab === 'policies' && (
        <div className="card">
          <h2 style={{ marginTop: 0 }}>Configured Safety Policies (Versioned — INV-06)</h2>
          <table>
            <thead>
              <tr>
                <th>Code</th>
                <th>Version</th>
                <th>Name</th>
                <th>Severity</th>
                <th>Rule Type</th>
                <th>Active</th>
              </tr>
            </thead>
            <tbody>
              {policies.map((p) => (
                <tr key={p.id}>
                  <td><code>{p.policyCode}</code></td>
                  <td>v{p.version}</td>
                  <td>{p.name}</td>
                  <td><span className="badge badge-info">{p.severity}</span></td>
                  <td>{p.ruleType}</td>
                  <td>{p.active ? 'Active' : 'Archived'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {tab === 'jobs' && (
        <div className="card">
          <h2 style={{ marginTop: 0 }}>Asynchronous Audit Queue Jobs (INV-02 / INV-07)</h2>
          <table>
            <thead>
              <tr>
                <th>External Call</th>
                <th>Status</th>
                <th>Attempts</th>
                <th>Queue Delay</th>
                <th>Last Error</th>
              </tr>
            </thead>
            <tbody>
              {jobs.map((j) => (
                <tr key={j.id}>
                  <td>{j.externalId}</td>
                  <td><span className="badge badge-info">{j.status}</span></td>
                  <td>{j.attemptCount}/{j.maxAttempts}</td>
                  <td>{j.queueDelayMs != null ? `${j.queueDelayMs} ms` : '-'}</td>
                  <td style={{ color: '#991b1b' }}>{j.lastError || '-'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
