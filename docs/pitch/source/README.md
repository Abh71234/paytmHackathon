# How the pitch deck and video are built

- `build-deck.js`: generates `Kavach-AI-Pitch.pptx` with pptxgenjs (needs `pptxgenjs react react-dom react-icons sharp`, and the screenshots in `img/`).
- `narrate.py`: voice-over from the slide notes with the open-source Kokoro TTS model (`pip install kokoro-onnx soundfile python-pptx`; model files from the kokoro-onnx GitHub releases).
- `record.js`: Playwright screen recording of the running app, paced to the demo voice lines (backend on :8080, frontend on :5173).
- `assemble.py`: ffmpeg assembly of slides + narration + demo into `Kavach-AI-Pitch-Video.mp4`.

The scripts use absolute scratch paths from the session that made them; change the paths at the top of each before re-running.
