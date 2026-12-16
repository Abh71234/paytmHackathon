# Paytm Kavach AI — Dec 20 Case Study Slide Deck

**Event:** Paytm Build for India AI Hackathon – Bengaluru (Pitch Round)  
**Theme:** `7. Cross-Cutting Plays` (*Trust as a product feature*)

---

## Slide 1: Title — Paytm Kavach AI
- **Tagline:** Making Trust a Visible, Everyday Product Feature Across Paytm
- **Team:** `[Your Team Name]` — `[Member Names & Roles]`
- **Core Idea:** Embedded AI Pre-Payment Scam Shield + Guided NPCI/RBI & 1930 Dispute Co-pilot

---

## Slide 2: Customer & Problem (With Grounded Evidence)
- **Who hurts most:**
  1. **Consumers (Tier 2–4, seniors, first-time UPI adopters):** Fear losing money to fake KYC SMS, OLX/refund "enter UPI PIN to receive" traps, malicious QR links, and remote-access APK scams.
  2. **Merchants (Kirana & SMBs):** Lose goods to forged/edited "Paytm Paid Successfully" screenshots when Soundbox/network lags.
- **Why today's flow breaks:**
  - Risk scoring runs silently on the backend—users get **zero plain-language explanation** before paying.
  - When a transaction fails or fraud happens, users face confusing jargon, slow ticket loops, and miss the **1930 Golden Hour** to freeze fraudster accounts.

---

## Slide 3: The Solution & Why AI Is Core
- **Feature 1 — Check Before You Pay (Pre-Pay Shield):**
  - Paste or upload any SMS, WhatsApp message, URL, `upi://pay` QR payload, or payment screenshot.
  - Returns a **Red / Amber / Green Trust Verdict** in **English, Hinglish, हिंदी, or ಕನ್ನಡ** with extracted entities (`VPA`, `Amount`, `Payee`) and clear next actions.
- **Feature 2 — Fix My Transaction (Guided Dispute Co-pilot):**
  - Reads Passbook context or receipt screenshot, extracts `UTR`, `Amount`, `VPA`, classifies **NPCI UDIR (`T+1`)** vs **1930 Golden Hour Fraud**, and builds a copyable 1930 + NPCI dispute packet & tracked ticket.
- **The AI-Removal Test:** Without multimodal vision (screenshot forgery detection) and multilingual NLP (decoding unseen Hinglish scam scripts & unstructured receipts), static blocklists and rule trees stop working.

---

## Slide 4: Functional Prototype Architecture (Live Demo Ready)
- **Backend:** Spring Boot 3.4 (Java 21) REST API (`http://localhost:8080`)
  - `PiiRedactorService`: Locally masks Aadhaar, PAN, Indian mobile numbers, and account numbers **before** LLM calls (DPDP Act data minimization).
  - `ScamAnalyzerService` + `GeminiClientService`: Live multimodal Gemini (`gemini-2.5-flash`) analysis with deterministic `HeuristicScamEngine` offline fallback.
  - `DisputeService`: NPCI UDIR / RBI TAT / 1930 classifier, evidence extractor, and ticket tracker.
- **Frontend:** React + Vite (`http://localhost:5173`)
  - 4-language switcher, DPDP consent toggle, 1-click scam presets, screenshot upload, 1-click scam-to-dispute escalation, and live ticket timeline.

---

## Slide 5: Live Demo Walkthrough (2-Minute Pitch Flow)
1. **Pre-Pay Check:** Click **"OLX Refund QR Trap"** in Hinglish -> Kavach masks the phone number locally (`DPDP Privacy Shield: 1 token masked`), parses `upi://pay`, flags `HIGH RISK (99/100)`, and warns *"paise receive karne ke liye PIN nahi daalna padta."*
2. **Escalation:** Click **"Already Paid? Open Guided Dispute & 1930 Flow"** -> switches to Tab 2.
3. **Guided Resolution:** Select a scenario (e.g., *Debited not received* -> `NPCI UDIR T+1` vs *OLX Collect Scam* -> `1930 Golden Hour`), copy the pre-filled **1930 Cybercrime Packet**, and submit a live tracked ticket (`KAV-2026-XXXX`).

---

## Slide 6: Market & 12–24 Month Capture *(Rough Estimates)*
- **Addressable Market:** ~400M+ UPI users and tens of millions of Indian QR merchants encountering payment anxiety, phishing attempts, or pending/failed UPI transactions.
- **12–24 Month Capture Funnel:**
  - **Phase 1 (Months 1–6):** Embed in Paytm Help & Pre-Pay Verify for top high-fraud corridors + Soundbox fake-screenshot verifier.
  - **Phase 2 (Months 6–18):** Target **15–20% monthly active engagement** across Paytm's active consumer/merchant base on trust checks or dispute tracking.
  - **Outcome:** Higher repeat UPI/merchant GTV and stronger cross-sell trust into Credit, Insurance, and Wealth.

---

## Slide 7: Why Paytm Wins (Right to Win)
- **Distribution at the exact anxiety moment:** QR scan screen, UPI intent sheet, Passbook history, and Paytm for Business / Soundbox.
- **Two-sided data advantage:** Combining Paytm's merchant reputation, velocity signals, and settlement ledger with AI explanations turns silent risk models into **visible customer trust**.
- **Merchant + Consumer Lock-in:** Competing UPI apps focus mostly on P2P; Paytm protects both sides of the counter.

---

## Slide 8: Regulatory, Privacy & Partner Route
- **Zero New Licence Needed:** Operates as an assistive trust & grievance UX layer inside Paytm's existing **NPCI TPAP / Payment Aggregator** framework.
- **Regulatory Alignment:**
  - **NPCI UDIR & RBI Failed-Txn TAT:** Clear `T+1` auto-reversal guidance (`₹100/day` penalty awareness) & 30-day RBI CMS Ombudsman routing.
  - **RBI Fraud Liability & 1930:** Prioritizes Golden Hour reporting and pre-fills NCRP / 1930 summaries.
  - **DPDP Act Compliance:** Explicit granular consent toggle + local PII redaction prior to external inference; ephemeral processing.

---

## Slide 9: Business Case, Key Risks & Mitigations
- **Business Case (Unit Economics):**
  - **Revenue/Retention Upside:** Retained transacting users + higher confidence on high-ticket UPI/merchant payments + reduced L1 support ticket handling cost via self-serve AI resolution.
  - **Cost Control:** Hybrid architecture—fast local rules/heuristics handle obvious patterns at near-zero cost; multimodal LLM is invoked only for ambiguous/image/complex vernacular inputs.
- **Key Risks & Mitigations:**
  1. *False-positive checkout friction* → Soft amber education nudges for uncertain cases; hard red warnings reserved for high-confidence traps (<1% drop guardrail).
  2. *Adversarial scammer phrasing* → Weekly feedback loop from 1930/support tickets into prompt & heuristic updates.
  3. *LLM latency / outage* → Instant deterministic fallback engine (`HeuristicScamEngine`) guarantees 100% uptime.

---

## Slide 10: 30–60 Day Pilot Plan & Resource Ask
- **Pilot Rollout:** 50,000–100,000 consumers in 2–3 high-fraud corridors + 10,000 Soundbox merchants for 45 days.
- **Prove-or-Kill Metric:** **End-to-End Resolution & Trust Retention** (% sessions resolved without human escalation or churn, with false-positive checkout drop `< 1%`).
- **Targets:** **>= 35% reduction** in dispute filing/resolution time and **>= 25% uplift** in 30-day transaction retention vs. control.
- **Resource Ask:** 1 PM, 2 Full-Stack/AI Engineers, 1 Risk Analyst, 1 Compliance Reviewer + ~₹3–5L 60-day pilot AI/telemetry budget.
