# Paytm Kavach AI — Trust Shield & Guided Dispute Co-pilot

Prototype for **Paytm Build for India AI Hackathon – Bengaluru** (Theme 7: *Cross-Cutting Plays — Trust as a product feature*).

## Project Structure
- `backend/` — Spring Boot 3.4 (Java 21) REST API with DPDP PII redaction, optional Gemini multimodal LLM integration, offline heuristic/NLP scam shield, and NPCI/RBI + 1930 guided dispute engine.
- `frontend/` — React + Vite UI with English, Hinglish, Hindi, and Kannada explanations.

## How to Run

### 1. Configure API Key (Optional)
Add your Gemini API key to `.env` at the project root:
```dotenv
GEMINI_API_KEY=your-gemini-api-key-here
GEMINI_MODEL=gemini-3.5-flash
```
*(Spring Boot automatically loads `../.env` on startup. If left blank, the built-in offline Kavach engine is used.)*

### 2. Start Spring Boot Backend (`http://localhost:8080`)
Requires Java 21 and Maven.
```bash
cd backend
# macOS: export JAVA_HOME=$(/usr/libexec/java_home -v 21)
# Linux: export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64   (or wherever JDK 21 is installed)
mvn spring-boot:run
```

### 3. Start React Frontend (`http://localhost:5173`)
```bash
cd frontend
npm install
npm run dev
```

### Or run everything in Docker (`http://localhost:8080`)
The Dockerfile builds the frontend, bundles it into the Spring Boot jar and serves the UI and API from one container.
```bash
docker build -t kavach-ai .
docker run -p 8080:8080 -e GEMINI_API_KEY=your-key kavach-ai
```

### Run the tests
```bash
cd backend && mvn test
```

## Deploy to Render
`render.yaml` is a Render Blueprint for a single Docker web service.

1. Push this repository to GitHub.
2. In the Render dashboard choose **New → Blueprint** and select the repository.
3. When asked, enter `GEMINI_API_KEY` (optional; leave empty to use the offline Kavach engine).
4. Deploy. The app is served at the `onrender.com` URL Render gives you; the health check is `/api/v1/health`.

Notes for the free plan:
- The service sleeps after ~15 minutes idle; the first request afterwards takes 30–60 s. Open the link a minute before a demo.
- Dispute tickets are kept in memory and are cleared whenever the service restarts or sleeps.

### Configuration (environment variables)
| Variable | Default | Purpose |
| --- | --- | --- |
| `GEMINI_API_KEY` | empty | Server Gemini key; empty means local engine only |
| `GEMINI_MODEL` | `gemini-3.5-flash` | Gemini model |
| `GEMINI_MAX_SERVER_CALLS_PER_HOUR` | `200` | Cap on calls made with the server key (protects your quota); one analysis uses 1–6 calls |
| `KAVACH_AGENT_MAX_TURNS` | `6` | Most model turns per analysis |
| `KAVACH_AGENT_TIME_BUDGET_SECONDS` | `40` | Agent time limit before falling back to the deterministic result |
| `KAVACH_AGENT_SEED` | `42` | Gemini sampling seed, for repeatable runs |
| `KAVACH_AGENT_TEMPERATURE` | empty | Leave empty to use the model's default |
| `RATE_LIMIT_PER_MINUTE` | `20` | Per-client limit on the two `/analyze` endpoints |
| `MAX_REQUEST_BYTES` | `6291456` | Largest accepted request body (screenshots are sent as base64) |
| `CORS_ALLOWED_ORIGINS` | localhost:5173 | Only needed if the UI is hosted on a different origin |
| `PORT` | `8080` | Set automatically by Render |

## How Kavach decides: tool-calling agent + deterministic policy
Both analyses run the same three stages. Every stage is listed in the response's `agentTrace` and shown in the UI under **How Kavach decided**.

1. **Planner (always, deterministic).** A fixed sequence of tool calls: extract UPI IDs / links / UTRs / amounts, scan for scam patterns, check each UPI ID against the fraud registry and verified merchants, check each link (official domain, lookalike, shortener, risky TLD, raw IP), look up UTRs in the passbook, classify the complaint.
2. **Agent (only with a Gemini key).** Gemini function calling (`toolConfig` mode `ANY`, fixed `seed`) over the same tools. The model investigates what the planner can't — text inside a screenshot, Hindi/Hinglish/Kannada complaints — and must finish by calling `submit_scam_verdict` / `submit_dispute_plan`. Tool results are PII-masked before the model sees them. Max turns and a time budget are enforced; any failure falls back to the planner result.
3. **Policy (always, deterministic).** The final answer comes from the tool evidence:
   - Scam: the model can never lower the evidence level. On text it can raise it at most to `CAUTION`; only with a screenshot (which the rules can't read) can it raise to `HIGH_RISK`. Its wording is used only when its level matches the final one.
   - Dispute: category = keyword classifier → passbook status → model's category (only when rules find nothing) → technical-decline default. Route, SLA, steps and the 1930 packet always come from a fixed catalogue.

Without a key the result is fully deterministic: the same input always gives the same answer.

Screenshots of the offline agent on four demo inputs (fake KYC link, tampered QR, genuine merchant QR, unauthorized-debit dispute) are in [`docs/screenshots/`](docs/screenshots/).

| Tool | What it does |
| --- | --- |
| `extract_payment_entities` | UPI IDs, links (with or without `https://`), `upi://pay` fields, UTRs, amounts |
| `scan_scam_patterns` | Weighted rules: PIN-to-receive, OTP/credential asks, fear + call-to-action, rewards, remote-access apps |
| `check_upi_id` | Reported-fraud registry, verified merchant name, bank/brand impersonation handles |
| `check_link` | Official domain allow-list, brand lookalikes, shorteners, risky TLDs, IPs |
| `lookup_transaction` | Passbook record and status for a UTR |
| `classify_incident` | Complaint category from the user's words |
| `get_resolution_policy` | Route, severity, SLA and steps for a category |

## Evals
Labelled datasets live in `backend/src/test/resources/evals/`: 40 scam messages (HIGH_RISK / CAUTION / SAFE, English, Hinglish, Hindi) and 17 dispute cases. Each is split into **dev** (rules were tuned on these) and **holdout** (written before the rewrite and never tuned on).

- `DeterministicEvalTest` runs on every `mvn test`: each case 3 times, no LLM. It fails the build on any inconsistency between repeats, any dangerous miss (HIGH_RISK → SAFE) or false alarm (SAFE → HIGH_RISK), or accuracy under 95% dev / 80% holdout. Report: `backend/target/evals/deterministic-report.md`.
- `LiveGeminiEvalTest` runs the same cases through the Gemini agent (opt-in, uses API quota):
  ```bash
  cd backend && KAVACH_LIVE_EVAL=true GEMINI_API_KEY=... KAVACH_EVAL_REPEATS=3 mvn test -Dtest=LiveGeminiEvalTest
  ```

Offline results ([before](docs/evals/baseline-before-agent.md) → [after](docs/evals/deterministic-report.md)):

| | Before | After |
| --- | --- | --- |
| Scam accuracy (all / dev / holdout) | 57.5% / 65.4% / 42.9% | 95.0% / 100% / 85.7% |
| Dangerous misses (HIGH_RISK → SAFE) | 3 | 0 |
| False alarms (SAFE → HIGH_RISK) | 0 | 0 |
| Dispute accuracy (all / dev / holdout) | 82.4% / 81.8% / 83.3% | 100% / 100% / 100% |
| Same answer on every repeat | 100% | 100% |

The two remaining holdout misses (a fake-support "share the OTP" message scored CAUTION instead of HIGH_RISK, and a "papa's new number, send money urgently" message scored SAFE instead of CAUTION) are left in on purpose: fixing them by adding their exact phrases would make the holdout number meaningless. The datasets are small and written by the team, so treat these as regression checks, not a measure of real-world accuracy.

## API Endpoints
- `GET /api/v1/health` — Backend & Gemini configuration status
- `POST /api/v1/scam/analyze` — Pre-payment SMS, URL, UPI QR, and screenshot scam analysis
- `GET /api/v1/disputes/scenarios` — Mock Paytm Passbook dispute scenarios
- `POST /api/v1/disputes/analyze` — AI classification, UTR/VPA extraction, NPCI/RBI SLA & 1930 summary
- `POST /api/v1/disputes/submit` — Submit tracked dispute ticket
- `GET /api/v1/disputes/tickets` — List tickets submitted from this browser (`X-Kavach-Client-Id` header)

## Privacy notes
- DPDP consent starts unticked; nothing is analysed until the user opts in.
- Aadhaar, PAN, phone and account numbers in text are masked before any Gemini call. UPI UTRs are kept so the AI can use them. Uploaded screenshots are sent to Gemini unmodified.
- Dispute tickets are a simulation and are not sent to Paytm, banks, NPCI or 1930.
