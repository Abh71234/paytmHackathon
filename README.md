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
GEMINI_MODEL=gemini-2.5-flash
```
*(Spring Boot automatically loads `../.env` on startup. If left blank, the built-in offline Kavach engine is used.)*

### 2. Start Spring Boot Backend (`http://localhost:8080`)
```bash
cd backend
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
mvn spring-boot:run
```

### 3. Start React Frontend (`http://localhost:5173`)
```bash
cd frontend
npm install
npm run dev
```

## API Endpoints
- `GET /api/v1/health` — Backend & Gemini configuration status
- `POST /api/v1/scam/analyze` — Pre-payment SMS, URL, UPI QR, and screenshot scam analysis
- `GET /api/v1/disputes/scenarios` — Mock Paytm Passbook dispute scenarios
- `POST /api/v1/disputes/analyze` — AI classification, UTR/VPA extraction, NPCI/RBI SLA & 1930 summary
- `POST /api/v1/disputes/submit` — Submit tracked dispute ticket
- `GET /api/v1/disputes/tickets` — List submitted tickets
