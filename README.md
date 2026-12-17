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
| `GEMINI_MAX_SERVER_CALLS_PER_HOUR` | `200` | Cap on calls made with the server key (protects your quota) |
| `RATE_LIMIT_PER_MINUTE` | `20` | Per-client limit on the two `/analyze` endpoints |
| `MAX_REQUEST_BYTES` | `6291456` | Largest accepted request body (screenshots are sent as base64) |
| `CORS_ALLOWED_ORIGINS` | localhost:5173 | Only needed if the UI is hosted on a different origin |
| `PORT` | `8080` | Set automatically by Render |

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
