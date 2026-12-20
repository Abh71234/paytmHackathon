"""Builds narration WAVs: one per slide (from speaker notes) and one per demo line."""
import json, re, sys
import numpy as np
import soundfile as sf
from pptx import Presentation
from kokoro_onnx import Kokoro

DECK = "/tmp/claude-0/s/512451722531/scratchpad/deck/Kavach-AI-Pitch.pptx"
OUT = "/tmp/claude-0/s/512451722531/scratchpad/video/audio/"
VOICE, SPEED = "af_heart", 1.0

DEMO = [
    "Here's the live prototype. I tick the privacy consent box, and paste a fake KYC message.",
    "Kavach flags it high risk, ninety-nine out of a hundred. The link puts the Paytm name on a lookalike domain.",
    "Open How Kavach decided, and you see every tool it ran, and what each one found.",
    "Next, a tampered QR code. The UPI ID belongs to Sharma Medicals, but the name says Ramesh Kumar, so Kavach warns that the QR may have been altered.",
    "Now, Fix My Transaction. Here, money was taken after the user installed an app from WhatsApp.",
    "Kavach finds the transaction, sees that the receiving UPI ID has twelve fraud reports, and builds a golden-hour plan, with the 1930 packet ready to copy.",
]

RESPELL = [
    (r"\bKavach\b", "Kuh-vutch"),
    (r"\bPaytm's\b", "Pay T M's"),
    (r"\bPaytm\b", "Pay T M"),
    (r"\bUPI ID\b", "U P I I D"),
    (r"\bUPI\b", "U P I"),
    (r"\b1930\b", "nineteen thirty"),
    (r"\bKYC\b", "K Y C"),
    (r"\bQR\b", "Q R"),
    (r"\bManish\b", "Muh-neesh"),
    (r"\blakh\b", "laakh"),
    (r"\bDPDP\b", "D P D P"),
    (r"\bNPCI\b", "N P C I"),
]


def speakable(t):
    for a, b in RESPELL:
        t = re.sub(a, b, t)
    return t


def main():
    k = Kokoro("/tmp/claude-0/s/512451722531/scratchpad/tts/kokoro-v1.0.onnx",
               "/tmp/claude-0/s/512451722531/scratchpad/tts/voices-v1.0.bin")
    manifest = {"slides": [], "demo": []}
    prs = Presentation(DECK)
    for i, slide in enumerate(prs.slides, start=1):
        notes = slide.notes_slide.notes_text_frame.text.strip() if slide.has_notes_slide else ""
        samples, sr = k.create(speakable(notes), voice=VOICE, speed=SPEED, lang="en-us")
        path = f"{OUT}slide-{i:02d}.wav"
        sf.write(path, samples, sr)
        manifest["slides"].append({"slide": i, "wav": path, "seconds": round(len(samples) / sr, 2), "text": notes})
        print(f"slide {i:2d}: {len(samples) / sr:5.1f}s")
    for j, line in enumerate(DEMO, start=1):
        samples, sr = k.create(speakable(line), voice=VOICE, speed=SPEED, lang="en-us")
        path = f"{OUT}demo-{j}.wav"
        sf.write(path, samples, sr)
        manifest["demo"].append({"line": j, "wav": path, "seconds": round(len(samples) / sr, 2), "text": line})
        print(f"demo {j}: {len(samples) / sr:5.1f}s")
    json.dump(manifest, open(OUT + "manifest.json", "w"), indent=2)


if __name__ == "__main__":
    main()
