# How Kavach plugs into the Paytm app

Video: [`Kavach-AI-Paytm-Integration.mp4`](Kavach-AI-Paytm-Integration.mp4) (2 min 46 s). The phone screens in it are concept mock-ups, not the real Paytm app.

Kavach is not a separate app. It is one backend service that the Paytm app calls at five moments where users already are.

## The five touchpoints

| # | Where in Paytm | What the user sees | Kavach call | AI used? |
|---|---|---|---|---|
| 1 | **Scan & Pay**: after the QR is scanned, before the PIN screen | Red / amber / green banner. On red, “Don't pay” becomes the main button | `POST /api/v1/scam/analyze` with the `upi://pay` payload | No: rules only, so payment is never slowed down |
| 2 | **Collect request**: the approve screen | “Approving this SENDS ₹9,500 from your account”, plus fraud reports on the requester | `POST /api/v1/scam/analyze` with requester UPI ID, amount and note | No |
| 3 | **Share a message**: Android share sheet (“Paytm Kavach”) and a “Scam Check” tile on the home screen | Verdict, reasons and “How Kavach decided”, in English, Hinglish, Hindi or Kannada | `POST /api/v1/scam/analyze` with text or `imageBase64`, and `language` | Yes: the Gemini agent reads screenshots and Indian-language text |
| 4 | **Passbook**: a “Report a problem” button on every transaction | UTR, amount and UPI ID already filled in; the right route (NPCI auto-reversal, bank, or 1930); “Call 1930” and “Share report”; ticket timeline | `POST /api/v1/disputes/analyze` with `utr`, then `POST /api/v1/disputes/submit` | Only for free-text or screenshot complaints |
| 5 | **Paytm for Business**: a “Verify a payment” tile for merchants | “Not received: don't hand over the goods”, and optionally a Soundbox announcement | `POST /api/v1/disputes/analyze` with the claimed `utr` or a screenshot | Only to read the screenshot |

Each of these surfaces would show the same `agentTrace` (“How Kavach decided”), so every warning comes with its reasons.

## Architecture

```
Paytm app (5 surfaces)
   │  HTTPS, signed-in user
   ▼
Paytm API gateway  ── auth, rate limits, feature flags, A/B buckets
   │
   ▼
Kavach service (this repo's Spring Boot backend, deployed in Paytm's cloud)
   1 Planner: fixed tool calls      2 Gemini agent: only when needed      3 Policy: final decision
   │                                   PII masked before any model call
   ├── Paytm systems (replace MockPaytmData): fraud-report registry, merchant directory (verified names),
   │                                            passbook / UPI switch (UTR lookup), settlement ledger
   └── Outside partners: NPCI UDIR (complaints, auto-reversal status), I4C 1930 / CFCFRMS (fraud reporting),
                         partner banks (fraud flag), Gemini (enterprise terms, data kept in India)
```

What changes in the code to go from prototype to production:

1. **Adapters instead of mock data.** `agent/MockPaytmData.java` is the only place the tools read data from. Replace it with clients for the fraud registry, merchant directory, passbook and settlement ledger; the tools, policy and agent stay the same.
2. **A rules-only mode for payment screens.** Add a request flag (for example `mode: "FAST"`) so Scan & Pay and collect requests skip the Gemini agent and answer in milliseconds. The planner and policy already work without the model.
3. **Collect requests and merchant checks.** Add an input type for collect requests (requester, amount, note) and a ledger lookup for “Verify a payment”, so these no longer rely on demo scenarios.
4. **Real complaint hand-off.** Send dispute tickets to NPCI UDIR and the 1930 reporting system instead of the simulated ticket store, and keep tickets in a database instead of memory.
5. **Identity.** Use the signed-in Paytm user instead of the browser `X-Kavach-Client-Id` header.

## Privacy

- Consent: the existing in-app consent covers the check; the share-to-Paytm flow asks once.
- Aadhaar, PAN, phone and account numbers are masked before any model call (already in the prototype).
- Screenshots only go to the model on the share flow, under Paytm's enterprise data terms, with no retention.

## Rollout (60 days)

| When | What | Who |
|---|---|---|
| Days 1–30 | The React frontend ships as a **Paytm Mini App**, reached from “Scam Check” and “Report a problem” | 50k users in 2–3 high-fraud districts; 2k merchants |
| Days 31–60 | **Native** banners in Scan & Pay, collect requests and the passbook, behind a feature flag; A/B test | 100k users vs control; 10k merchants |
| Day 60 | Go wider only if disputes are filed ≥ 35% faster and warned users stay, with < 1% drop on genuine payments | — |
