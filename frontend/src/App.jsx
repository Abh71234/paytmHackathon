import React, { useEffect, useState } from 'react';
import {
  analyzeDispute,
  analyzeScam,
  fetchDisputeScenarios,
  fetchDisputeTickets,
  fetchHealth,
  submitDisputeTicket,
} from './api.js';

const LANGUAGES = [
  { code: 'en', label: 'English' },
  { code: 'hi-en', label: 'Hinglish' },
  { code: 'hi', label: 'हिंदी' },
  { code: 'kn', label: 'ಕನ್ನಡ' },
];

const SCAM_PRESETS = [
  {
    id: 'olx',
    label: 'OLX Refund QR Trap',
    inputType: 'QR_PAYLOAD',
    text: 'upi://pay?pa=refunddesk99@okaxis&pn=Paytm%20Helpline&am=9500&tn=Claim%20Cashback%20Refund — Buyer said enter UPI PIN to receive Rs 9,500. Call 9876543210 if stuck.',
  },
  {
    id: 'kyc',
    label: 'Fake KYC Block SMS',
    inputType: 'SMS',
    text: 'URGENT: Your Paytm Wallet & PAN ABCDE1234F KYC will be suspended tonight! Update immediately at https://bit.ly/paytm-kyc-verify-now or download PaytmSupport.apk',
  },
  {
    id: 'safe',
    label: 'Genuine Kirana QR',
    inputType: 'QR_PAYLOAD',
    text: 'upi://pay?pa=paytmqr28100505@paytm&pn=Shree%20Ganesh%20Kirana&am=240&tn=Groceries',
  },
];

// Keep in step with kavach.limits.max-request-bytes (6 MB of base64 ≈ 4.5 MB of image).
const MAX_IMAGE_BYTES = 4 * 1024 * 1024;
const ALLOWED_IMAGE_TYPES = ['image/png', 'image/jpeg', 'image/webp', 'image/heic', 'image/heif'];

function readFileAsBase64(file) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result || ''));
    reader.onerror = () => reject(new Error('Failed to read image file'));
    reader.readAsDataURL(file);
  });
}

const ENTITY_LABEL = {
  vpa: 'UPI ID',
  payeeName: 'Payee name',
  amount: 'Amount',
  note: 'Note',
  urlOrUri: 'Link',
};

const SOURCE_LABEL = { PLANNER: 'Rule', MODEL: 'Gemini', POLICY: 'Policy' };

function DecisionTrace({ steps }) {
  if (!steps || steps.length === 0) return null;
  return (
    <details className="trace-box">
      <summary>How Kavach decided ({steps.length} steps)</summary>
      <ol className="trace-list">
        {steps.map((s) => (
          <li key={s.step}>
            <span className={`trace-src trace-${s.source.toLowerCase()}`}>
              {SOURCE_LABEL[s.source] || s.source}
            </span>
            <code>{s.tool}</code>
            {s.input && <span className="trace-input"> ({s.input})</span>}
            <div className="trace-output">{s.output}</div>
          </li>
        ))}
      </ol>
    </details>
  );
}

function ConsentHint() {
  return (
    <div className="hint-text consent-hint">
      Tick the DPDP consent box above to run the analysis.
    </div>
  );
}

export default function App() {
  const [activeTab, setActiveTab] = useState('scam');
  const [language, setLanguage] = useState('hi-en');
  // Consent must be an affirmative action under the DPDP Act, so it starts unticked.
  const [dpdpConsent, setDpdpConsent] = useState(false);
  const [geminiApiKey, setGeminiApiKey] = useState('');
  const [showSettings, setShowSettings] = useState(false);
  const [backendHealth, setBackendHealth] = useState(null);

  // Scam Shield state
  const [inputType, setInputType] = useState('SMS');
  const [scamText, setScamText] = useState(SCAM_PRESETS[0].text);
  const [scamImage, setScamImage] = useState(null);
  const [scamLoading, setScamLoading] = useState(false);
  const [scamError, setScamError] = useState('');
  const [scamResult, setScamResult] = useState(null);

  // Dispute Co-pilot state
  const [scenarios, setScenarios] = useState([]);
  const [selectedScenarioId, setSelectedScenarioId] = useState('TXN-SCAM-002');
  const [customIncident, setCustomIncident] = useState('');
  const [customUtr, setCustomUtr] = useState('');
  const [customAmount, setCustomAmount] = useState('');
  const [disputeImage, setDisputeImage] = useState(null);
  const [disputeLoading, setDisputeLoading] = useState(false);
  const [disputeError, setDisputeError] = useState('');
  const [disputeResult, setDisputeResult] = useState(null);
  const [tickets, setTickets] = useState([]);
  const [submittingTicket, setSubmittingTicket] = useState(false);
  const [copiedLabel, setCopiedLabel] = useState('');

  useEffect(() => {
    fetchHealth()
      .then(setBackendHealth)
      .catch(() => setBackendHealth({ status: 'DOWN', geminiConfigured: false }));

    fetchDisputeScenarios()
      .then((list) => {
        setScenarios(list);
        if (list.length > 0) {
          setSelectedScenarioId(list[0].id);
        }
      })
      .catch(() => {});

    fetchDisputeTickets()
      .then(setTickets)
      .catch(() => {});
  }, []);

  async function handleScamAnalyze(e) {
    e.preventDefault();
    setScamError('');
    setScamLoading(true);
    try {
      const res = await analyzeScam({
        inputType,
        textContent: scamText,
        language,
        imageBase64: scamImage?.dataUrl || null,
        imageMimeType: scamImage?.mimeType || null,
        apiKey: geminiApiKey || null,
        dpdpConsentGranted: dpdpConsent,
      });
      setScamResult(res);
    } catch (err) {
      setScamError(err.message);
    } finally {
      setScamLoading(false);
    }
  }

  async function handleDisputeAnalyze(e) {
    e.preventDefault();
    setDisputeError('');
    setDisputeLoading(true);
    try {
      const res = await analyzeDispute({
        scenarioId: customIncident.trim() ? null : selectedScenarioId,
        incidentSummary: customIncident.trim() || null,
        utr: customUtr.trim() || null,
        amountInr: customAmount.trim() || null,
        language,
        imageBase64: disputeImage?.dataUrl || null,
        imageMimeType: disputeImage?.mimeType || null,
        apiKey: geminiApiKey || null,
        dpdpConsentGranted: dpdpConsent,
      });
      setDisputeResult(res);
    } catch (err) {
      setDisputeError(err.message);
    } finally {
      setDisputeLoading(false);
    }
  }

  async function handleSubmitTicket() {
    if (!disputeResult) return;
    setSubmittingTicket(true);
    try {
      const activeScenario = scenarios.find((s) => s.id === selectedScenarioId);
      const summaryText =
        customIncident.trim() || activeScenario?.userNote || 'UPI grievance submitted via Kavach AI';
      const ticket = await submitDisputeTicket({
        npciCategory: disputeResult.npciCategory,
        incidentSummary: summaryText,
        utr: disputeResult.extractedEvidence?.utr || customUtr || '',
        amountInr: disputeResult.extractedEvidence?.amount || customAmount || '',
        counterpartyVpa: disputeResult.extractedEvidence?.vpa || '',
        cyber1930Summary: disputeResult.cyber1930Summary || '',
      });
      setTickets((prev) => [ticket, ...prev]);
    } catch (err) {
      setDisputeError(err.message);
    } finally {
      setSubmittingTicket(false);
    }
  }

  function escalateToDisputeFromScam() {
    if (!scamResult) return;
    setCustomIncident(
      `Suspected scam (${scamResult.scamCategory}): ${scamResult.redactedPreview || scamText}`
    );
    setCustomAmount(scamResult.extractedEntities?.amount || '');
    setSelectedScenarioId('');
    setActiveTab('dispute');
  }

  async function handleImagePick(event, setter, setError) {
    const input = event.target;
    const file = input.files?.[0];
    if (!file) return;
    setError('');
    if (file.type && !ALLOWED_IMAGE_TYPES.includes(file.type)) {
      setError('Please upload a PNG, JPEG, WEBP or HEIC screenshot.');
      input.value = '';
      return;
    }
    if (file.size > MAX_IMAGE_BYTES) {
      setError('Screenshot is too large. Please upload an image under 4 MB.');
      input.value = '';
      return;
    }
    try {
      const dataUrl = await readFileAsBase64(file);
      setter({ name: file.name, mimeType: file.type || 'image/png', dataUrl });
    } catch (err) {
      setError(err.message);
    }
    // Reset so picking the same file again after "Remove" still fires onChange.
    input.value = '';
  }

  function copyText(text, label) {
    navigator.clipboard?.writeText(text);
    setCopiedLabel(label);
    setTimeout(() => setCopiedLabel(''), 1800);
  }

  const riskBadgeClass =
    scamResult?.riskLevel === 'HIGH_RISK'
      ? 'badge-danger'
      : scamResult?.riskLevel === 'CAUTION'
      ? 'badge-warn'
      : 'badge-safe';

  return (
    <div className="app-shell">
      <header className="topbar">
        <div className="brand-group">
          <div className="brand-mark">
            <span className="pay">Pay</span>
            <span className="tm">tm</span>
            <span className="kavach-pill">Kavach AI</span>
          </div>
          <p className="brand-sub">
            Pre-Payment Scam Shield &amp; NPCI/RBI Guided Dispute Co-pilot
          </p>
        </div>

        <div className="header-controls">
          <div className="lang-pills" role="group" aria-label="Explanation language">
            {LANGUAGES.map((l) => (
              <button
                key={l.code}
                type="button"
                className={`lang-btn ${language === l.code ? 'active' : ''}`}
                onClick={() => setLanguage(l.code)}
              >
                {l.label}
              </button>
            ))}
          </div>

          <button
            type="button"
            className="settings-btn"
            onClick={() => setShowSettings((s) => !s)}
          >
            {backendHealth?.geminiConfigured || geminiApiKey
              ? 'AI: Gemini Live'
              : 'AI: Local Engine'}
          </button>
        </div>
      </header>

      {showSettings && (
        <section className="settings-drawer">
          <div>
            <strong>Backend Status:</strong>{' '}
            <span className={backendHealth?.status === 'UP' ? 'status-up' : 'status-down'}>
              {backendHealth?.status || 'Checking...'}
            </span>{' '}
            | Server GEMINI_API_KEY:{' '}
            <strong>{backendHealth?.geminiConfigured ? 'Configured' : 'Not set (Fallback active)'}</strong>
          </div>
          <div className="settings-input-row">
            <input
              type="password"
              placeholder="Optional: Paste temporary Gemini API Key for multimodal screenshot OCR"
              value={geminiApiKey}
              onChange={(e) => setGeminiApiKey(e.target.value)}
            />
            <span className="hint-text">
              Key stays in memory for this session only. Aadhaar, PAN, phone and account numbers in
              text are masked before the AI call; uploaded screenshots are sent as-is.
            </span>
          </div>
        </section>
      )}

      <div className="dpdp-bar">
        <label className="dpdp-toggle">
          <input
            type="checkbox"
            checked={dpdpConsent}
            onChange={(e) => setDpdpConsent(e.target.checked)}
          />
          <span>
            <strong>DPDP Act Consent:</strong> Allow Kavach AI to locally mask PII (Aadhaar, PAN,
            mobile numbers) and analyze this input for fraud &amp; grievance assistance.
          </span>
        </label>
      </div>

      <nav className="mode-tabs">
        <button
          type="button"
          className={`mode-tab ${activeTab === 'scam' ? 'active' : ''}`}
          onClick={() => setActiveTab('scam')}
        >
          1. Check Before You Pay (Scam Shield)
        </button>
        <button
          type="button"
          className={`mode-tab ${activeTab === 'dispute' ? 'active' : ''}`}
          onClick={() => setActiveTab('dispute')}
        >
          2. Fix My Transaction (Guided Dispute &amp; 1930)
        </button>
      </nav>

      {activeTab === 'scam' ? (
        <main className="grid-two">
          <section className="card">
            <div className="card-header">
              <h2>Analyze Suspicious Link, QR, SMS or Screenshot</h2>
              <span className="chip">Zero-Integration Pre-Pay Check</span>
            </div>

            <div className="preset-row">
              <span className="preset-label">Try 1-click demo:</span>
              {SCAM_PRESETS.map((p) => (
                <button
                  key={p.id}
                  type="button"
                  className="preset-btn"
                  onClick={() => {
                    setInputType(p.inputType);
                    setScamText(p.text);
                    setScamImage(null);
                  }}
                >
                  {p.label}
                </button>
              ))}
            </div>

            <form onSubmit={handleScamAnalyze} className="stack">
              <div className="field-row">
                <label>Input Source</label>
                <select value={inputType} onChange={(e) => setInputType(e.target.value)}>
                  <option value="SMS">SMS / WhatsApp Message</option>
                  <option value="LINK">Payment Link / URL</option>
                  <option value="QR_PAYLOAD">UPI QR Payload (upi://pay?...)</option>
                  <option value="UPI_ID">UPI ID / VPA</option>
                  <option value="SCREENSHOT">Payment / QR Screenshot</option>
                </select>
              </div>

              <div className="field-row">
                <label>Paste Message, UPI Link, or QR String</label>
                <textarea
                  rows={5}
                  value={scamText}
                  onChange={(e) => setScamText(e.target.value)}
                  placeholder="Paste suspicious WhatsApp text, SMS, upi://pay?... string, or sender VPA..."
                />
              </div>

              <div className="field-row">
                <label>Optional: Upload Fake Payment / QR Screenshot</label>
                <input
                  type="file"
                  accept="image/*"
                  onChange={(e) => handleImagePick(e, setScamImage, setScamError)}
                />
                {scamImage && (
                  <div className="upload-pill">
                    <span>Attached: {scamImage.name}</span>
                    <button type="button" onClick={() => setScamImage(null)}>
                      Remove
                    </button>
                  </div>
                )}
              </div>

              {scamError && <div className="error-box">{scamError}</div>}

              {!dpdpConsent && <ConsentHint />}

              <button type="submit" className="primary-btn" disabled={scamLoading || !dpdpConsent}>
                {scamLoading ? 'Analyzing with Kavach AI...' : 'Run Kavach Trust Check'}
              </button>
            </form>
          </section>

          <section className="card">
            <div className="card-header">
              <h2>AI Trust Breakdown</h2>
              {scamResult && (
                <span className={`badge ${riskBadgeClass}`}>
                  {scamResult.riskLevel.replace('_', ' ')} ({scamResult.riskScore}/100)
                </span>
              )}
            </div>

            {!scamResult ? (
              <div className="empty-state">
                <p>
                  Run a check on the left to inspect plain-language risk scoring, extracted UPI
                  entities, and DPDP PII redaction.
                </p>
              </div>
            ) : (
              <div className="stack">
                <div className={`verdict-banner ${riskBadgeClass}`}>
                  <div className="verdict-cat">{scamResult.scamCategory}</div>
                  <h3>{scamResult.headline}</h3>
                  <p>{scamResult.plainExplanation}</p>
                </div>

                <div className="dpdp-pill">
                  <span>{scamResult.dpdpNotice}</span>
                  <span className="engine-tag">{scamResult.analysisMode}</span>
                </div>

                <div>
                  <h4>Detected Red Flags &amp; Signals</h4>
                  <ul className="flag-list">
                    {scamResult.redFlags.map((flag, i) => (
                      <li key={i}>{flag}</li>
                    ))}
                  </ul>
                </div>

                {scamResult.extractedEntities &&
                  Object.keys(scamResult.extractedEntities).length > 0 && (
                    <div>
                      <h4>Extracted Payment Entities</h4>
                      <div className="kv-grid">
                        {Object.entries(scamResult.extractedEntities).map(([k, v]) => (
                          <div key={k} className="kv-item">
                            <span className="kv-key">{ENTITY_LABEL[k] || k}</span>
                            <span className="kv-val">{v}</span>
                          </div>
                        ))}
                      </div>
                    </div>
                  )}

                <DecisionTrace steps={scamResult.agentTrace} />

                <div className="action-box">
                  <strong>Recommended Next Step:</strong>
                  <p>{scamResult.recommendedAction}</p>
                  {scamResult.riskLevel !== 'SAFE' && (
                    <button
                      type="button"
                      className="secondary-btn"
                      onClick={escalateToDisputeFromScam}
                    >
                      Already Paid? Open Guided Dispute &amp; 1930 Flow →
                    </button>
                  )}
                </div>
              </div>
            )}
          </section>
        </main>
      ) : (
        <main className="grid-two">
          <section className="card">
            <div className="card-header">
              <h2>Select Failed / Disputed Transaction or Describe Incident</h2>
              <span className="chip">NPCI UDIR + 1930 Co-pilot</span>
            </div>

            <form onSubmit={handleDisputeAnalyze} className="stack">
              <div className="scenario-list">
                {scenarios.map((txn) => (
                  <button
                    key={txn.id}
                    type="button"
                    className={`scenario-card ${
                      !customIncident.trim() && selectedScenarioId === txn.id ? 'selected' : ''
                    }`}
                    onClick={() => {
                      setSelectedScenarioId(txn.id);
                      setCustomIncident('');
                      setCustomUtr('');
                      setCustomAmount('');
                    }}
                  >
                    <div className="scenario-top">
                      <strong>{txn.title}</strong>
                      <span className="amount-tag">₹{txn.amountInr}</span>
                    </div>
                    <div className="scenario-meta">
                      <span>{txn.merchantOrCounterparty}</span>
                      <span>UTR: {txn.utr}</span>
                    </div>
                  </button>
                ))}
              </div>

              <div className="divider-label">OR enter custom incident / screenshot</div>

              <div className="field-row">
                <label>Describe What Happened</label>
                <textarea
                  rows={3}
                  value={customIncident}
                  onChange={(e) => setCustomIncident(e.target.value)}
                  placeholder="E.g. Rs 5,000 debited for UPI UTR 635190112233 but merchant did not receive..."
                />
              </div>

              <div className="two-col-inputs">
                <div className="field-row">
                  <label>UTR / Ref (Optional)</label>
                  <input
                    type="text"
                    value={customUtr}
                    onChange={(e) => setCustomUtr(e.target.value)}
                    placeholder="12-digit UTR"
                  />
                </div>
                <div className="field-row">
                  <label>Amount ₹ (Optional)</label>
                  <input
                    type="text"
                    value={customAmount}
                    onChange={(e) => setCustomAmount(e.target.value)}
                    placeholder="e.g. 5000"
                  />
                </div>
              </div>

              <div className="field-row">
                <label>Optional: Upload Payment Receipt / Screenshot</label>
                <input
                  type="file"
                  accept="image/*"
                  onChange={(e) => handleImagePick(e, setDisputeImage, setDisputeError)}
                />
                {disputeImage && (
                  <div className="upload-pill">
                    <span>Attached: {disputeImage.name}</span>
                    <button type="button" onClick={() => setDisputeImage(null)}>
                      Remove
                    </button>
                  </div>
                )}
              </div>

              {disputeError && <div className="error-box">{disputeError}</div>}

              {!dpdpConsent && <ConsentHint />}

              <button type="submit" className="primary-btn" disabled={disputeLoading || !dpdpConsent}>
                {disputeLoading ? 'Generating NPCI/RBI Action Plan...' : 'Build Guided Dispute Plan'}
              </button>
            </form>
          </section>

          <section className="card">
            <div className="card-header">
              <h2>NPCI / RBI Resolution &amp; 1930 Packet</h2>
              {disputeResult && <span className="badge badge-info">{disputeResult.severity}</span>}
            </div>

            {!disputeResult ? (
              <div className="empty-state">
                <p>
                  Pick a mock Paytm passbook transaction or describe an issue to classify the
                  NPCI/RBI route, SLA timeline, and generate a ready-to-file 1930 packet.
                </p>
              </div>
            ) : (
              <div className="stack">
                <div className="sla-card">
                  <div className="verdict-cat">{disputeResult.npciCategory}</div>
                  <strong>{disputeResult.regulatoryRoute}</strong>
                  <p className="sla-line">SLA: {disputeResult.slaTimeline}</p>
                  <p>{disputeResult.plainGuidance}</p>
                </div>

                <div>
                  <h4>Step-by-Step Guided Action Checklist</h4>
                  <div className="steps-list">
                    {disputeResult.guidedSteps.map((st) => (
                      <div key={st.stepNumber} className="step-item">
                        <div className="step-num">{st.stepNumber}</div>
                        <div>
                          <div className="step-title">
                            {st.title} <span className="owner-tag">{st.owner}</span>
                          </div>
                          <p>{st.detail}</p>
                        </div>
                      </div>
                    ))}
                  </div>
                </div>

                <DecisionTrace steps={disputeResult.agentTrace} />

                <div className="packet-box">
                  <div className="packet-head">
                    <h4>1930 Cybercrime / NPCI Dispute Summary</h4>
                    <button
                      type="button"
                      className="copy-btn"
                      onClick={() => copyText(disputeResult.cyber1930Summary, '1930')}
                    >
                      {copiedLabel === '1930' ? 'Copied!' : 'Copy 1930 Packet'}
                    </button>
                  </div>
                  <pre>{disputeResult.cyber1930Summary}</pre>
                </div>

                <button
                  type="button"
                  className="primary-btn"
                  onClick={handleSubmitTicket}
                  disabled={submittingTicket}
                >
                  {submittingTicket ? 'Submitting...' : 'Submit Tracked Dispute Ticket'}
                </button>
                <p className="hint-text">
                  Prototype: tickets are simulated and are not sent to Paytm, your bank, NPCI or 1930.
                  To report real fraud, call 1930 or visit cybercrime.gov.in.
                </p>
              </div>
            )}

            {tickets.length > 0 && (
              <div className="tickets-section">
                <h4>Live Submitted Dispute Tickets</h4>
                {tickets.map((t) => (
                  <div key={t.ticketId} className="ticket-card">
                    <div className="ticket-top">
                      <strong>{t.ticketId}</strong>
                      <span className="badge badge-safe">{t.status}</span>
                    </div>
                    <div className="ticket-meta">
                      Category: {t.npciCategory} | UTR: {t.utr} | Amount: {t.amountInr}
                    </div>
                    <ul className="timeline-list">
                      {t.timelineEvents.map((ev, idx) => (
                        <li key={idx}>{ev}</li>
                      ))}
                    </ul>
                  </div>
                ))}
              </div>
            )}
          </section>
        </main>
      )}
    </div>
  );
}
