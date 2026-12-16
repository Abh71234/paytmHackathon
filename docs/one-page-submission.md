# Paytm Kavach AI — One-Page Idea Proposal

**Event:** Paytm Build for India AI Hackathon – Bengaluru  
**Submission Track:** Stage 1 (One-Page Idea Proposal)

---

### 1. Team and Theme
- **Team Name:** `[Your Team Name]`
- **Members:** `[Member 1 – Role]`, `[Member 2 – Role]`
- **Theme:** `7. Cross-Cutting Plays` *(Prompt: Trust as a product feature)*

### 2. Customer and Problem
- **Who has the problem:** Everyday UPI consumers (especially Tier 2–4 users, senior citizens, and first-time digital adopters) and small QR/Soundbox merchants.
- **How they cope today:** Users hesitate to transact, forward suspicious links/screenshots to family on WhatsApp, fall for "enter UPI PIN to receive refund" social engineering, or struggle with jargon-heavy dispute forms after a failed or fraudulent payment. Merchants rely on visual confirmation of buyer phone screens when Soundbox alerts lag, exposing them to edited fake-payment screenshots.
- **What is broken:** Fraud detection today is silent and reactive. Users only discover risk *after* money leaves their account, and post-incident grievance handling is fragmented across generic FAQ trees, bank portals, and 1930 reporting.

### 3. The Idea
**Paytm Kavach AI** is an embedded **pre-payment scam shield and post-incident dispute co-pilot** inside Paytm:
1. **Check Before You Pay:** Users paste or upload any suspicious SMS, WhatsApp message, payment link, `upi://pay` QR payload, or payment screenshot to receive an instant Red/Amber/Green trust verdict and plain-language breakdown in **English, Hinglish, Hindi, or Kannada**.
2. **Fix My Transaction:** When a payment fails or fraud occurs, Kavach AI extracts UTR/amount/VPA from text or receipts, classifies the exact **NPCI UDIR / RBI / 1930** route, displays the regulatory SLA, and generates a ready-to-submit dispute & 1930 cybercrime packet.

- **Why AI is core (Removal Test):** Remove multimodal and NLP AI and the product breaks—static blocklists and rule-based FAQ bots cannot inspect forged payment screenshots, interpret novel Hinglish/vernacular social-engineering scripts, or extract structured dispute evidence from unstructured receipts.

### 4. Market and Capture *(Rough Estimates)*
- **Target segment:** Digital payment users and micro/SMB QR merchants across Tier 1–4 India, with highest impact among anxiety-prone first-time users and high-ticket P2M/P2P transactions.
- **Addressable market:** India's ~400M+ unique UPI users and tens of millions of QR merchants facing phishing, collect-request scams, and stuck-transaction anxiety.
- **12–24 month capture:** Embedded natively across Paytm's active consumer + merchant base, targeting **15–20% monthly active usage** on pre-pay trust checks or dispute tracking within 18 months—driving measurable retention and higher confidence in high-value BFSI transactions.

### 5. Why Paytm
- **Right at the payment trigger:** Paytm controls the exact moments of anxiety—QR scan, UPI intent, Passbook history, and Paytm for Business / Soundbox alerts.
- **Two-sided trust flywheel:** Protecting both *consumers* (from phishing/collect scams) and *merchants* (from forged screenshots) creates a defensible brand differentiator built on Paytm's merchant graph and risk telemetry.

### 6. Regulatory and Partner Route
- **Within existing norms:** Operates as an assistive UX, education, and grievance-routing layer under Paytm's existing **NPCI TPAP / Payment Aggregator** operations—no new banking or lending licence required.
- **Compliance built in:**
  - **NPCI UDIR & RBI Norms:** Maps technical declines to `T+1` auto-reversal SLAs and Ombudsman escalation paths, and routes fraud to immediate bank lien / **1930 National Cybercrime Helpline** reporting during the Golden Hour.
  - **DPDP Act Privacy Shield:** Enforces explicit user consent before analysis and locally redacts sensitive PII (Aadhaar, PAN, mobile numbers, account numbers) before LLM inference.
- **Open question:** Calibrating risk warning thresholds so genuine merchant checkouts remain frictionless (<1% false-positive abandonment).

### 7. First Pilot (30–60 Days)
- **Pilot scope:** Enable Kavach AI inside Paytm Help & Pre-Pay Verify for **50,000–100,000 users** across 2–3 high-fraud corridors, plus a fake-screenshot check toggle for **10,000 Soundbox merchants**.
- **Single prove-or-kill metric:** **End-to-End Resolution & Trust Retention** — % of anxiety/dispute sessions resolved cleanly without human escalation or app churn (with false-positive checkout drop `< 1%`).
- **Target value:** **>= 35% reduction** in time-to-file/resolve disputes and **>= 25% uplift** in 30-day transaction retention among users who triggered a Kavach warning or dispute workflow vs. control.

### 8. What You Need
- **Team:** 1 Product Manager, 2 Full-Stack/AI Engineers, 1 Fraud/Risk Analyst, 1 Legal/Compliance Reviewer.
- **Budget:** ~₹3–5 Lakhs for 60-day pilot multimodal LLM inference, latency monitoring, and telemetry.
- **Data & Partners:** Anonymized historical phishing/scam patterns, NPCI UDIR reason-code mappings, merchant trust flags, and internal Customer Support / Cyber-desk workflow hooks.
