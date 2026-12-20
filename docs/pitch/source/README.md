# How the pitch deck and product video are built

Deck:
- `build-deck.js`: generates `Kavach-AI-Pitch.pptx` with pptxgenjs (needs `pptxgenjs react react-dom react-icons sharp`, and the app screenshots in `img/`).

Product walkthrough video (`walkthrough/`):
- `lines.py`: voice-over lines, spoken with the open-source Kokoro TTS model (`pip install kokoro-onnx soundfile`; model files from the kokoro-onnx GitHub releases).
- `record.js`: Playwright screen recording of the running app (backend on :8080, frontend on :5173), with a visible cursor, paced to each voice line.
- `assemble.py`: ffmpeg assembly of title card, recording, narration and burned-in subtitles.

Paytm integration concept video (`integration/`):
- `concept.html`: animated phone mock-ups of the five Paytm touchpoints, the architecture and the rollout (open it in a 1920×1080 browser window).
- `lines.py`, `record.js`, `assemble.py`: same pipeline as the walkthrough (voice-over, paced recording, ffmpeg assembly with subtitles).

The scripts use absolute scratch paths from the session that made them; change the paths at the top of each before re-running.
