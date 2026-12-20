"""Narration for the product walkthrough video; generates one WAV per line + manifest.json."""
import json, re, sys
import soundfile as sf
from kokoro_onnx import Kokoro

OUT = "/tmp/claude-0/s/512451722531/scratchpad/integ/audio/"
LINES = [
    "Here's how Kavach fits into the Paytm app. It isn't a separate app. It shows up at five moments where users already are:",
    "scan and pay, collect requests, a shared message, the passbook, and the merchant's Paytm for Business app.",
    "First, scan and pay. When the user scans a QR code, Kavach checks the UPI ID, the name and the amount, before the PIN screen.",
    "A scam QR gets a red warning, and Don't pay becomes the main button. This path uses only the fast rule checks, so nobody waits for AI.",
    "Second, collect requests. Scammers send a request and call it a refund. Kavach says it plainly: approving this sends nine thousand five hundred rupees from your account.",
    "Third, any suspicious message. From WhatsApp or SMS, the user shares the message, or a screenshot, to Paytm.",
    "This is where the Gemini agent helps most. It reads screenshots, Hindi and Hinglish, checks the links and UPI IDs with Kavach's tools, and explains the verdict in the user's own language.",
    "Fourth, the passbook. Every transaction gets a Report a problem button.",
    "Kavach already knows the UTR, the amount and the UPI ID, so the user types nothing. For fraud, it says: call 1930 within the golden hour, with the report ready to share. A failed payment would instead get NPCI's automatic reversal, and its deadline.",
    "Fifth, merchants. In Paytm for Business, a shopkeeper can check a customer's payment screenshot against the settlement ledger.",
    "If the money hasn't arrived, Kavach says so, and the Soundbox can say it out loud, before the goods leave the shop.",
    "Under the hood, Kavach is one internal service behind Paytm's API gateway. Every surface in the app calls the same three endpoints.",
    "The prototype's mock data is swapped for adapters to Paytm's own systems: the fraud registry, the merchant directory, the passbook, and the settlement ledger. Complaints go to NPCI's dispute system and to 1930, and Gemini is called only when the rules aren't enough.",
    "Rollout is gradual. In the first thirty days, our React app ships as a Paytm mini app, for fifty thousand pilot users.",
    "Then the warnings move into the native pay and passbook screens, behind a feature flag, with an A B test. At day sixty, we go wider only if the numbers hold.",
    "That's Kavach inside Paytm: trust, at the exact moment it's needed.",
]
RESPELL = [
    (r"\bKavach\b", "Kuh-vutch"), (r"\bPaytm\b", "Pay T M"), (r"\bUPI ID\b", "U P I I D"), (r"\bUPI PIN\b", "U P I pin"),
    (r"\bUPI\b", "U P I"), (r"\b1930\b", "nineteen thirty"), (r"\bKYC\b", "K Y C"), (r"\bQR\b", "Q R"),
    (r"\bOLX\b", "O L X"), (r"\bPAN\b", "pan"), (r"\bNPCI\b", "N P C I"), (r"\bNPCI's\b", "N P C I's"), (r"\bUTR\b", "U T R"), (r"\bSMS\b", "S M S"), (r"\bAPI\b", "A P I"), (r"\bKavach's\b", "Kuh-vutch's"), (r"\bkirana\b", "kiraana"),
]


def speakable(t):
    for a, b in RESPELL:
        t = re.sub(a, b, t)
    return t


k = Kokoro("/tmp/claude-0/s/512451722531/scratchpad/tts/kokoro-v1.0.onnx",
           "/tmp/claude-0/s/512451722531/scratchpad/tts/voices-v1.0.bin")
man = []
for i, line in enumerate(LINES, start=1):
    samples, sr = k.create(speakable(line), voice="af_heart", speed=1.0, lang="en-us")
    path = f"{OUT}line-{i:02d}.wav"
    sf.write(path, samples, sr)
    man.append({"line": i, "wav": path, "seconds": round(len(samples) / sr, 2), "text": line})
    print(f"{i:2d} {len(samples) / sr:5.1f}s")
json.dump(man, open(OUT + "manifest.json", "w"), indent=2)
print("total", round(sum(m["seconds"] for m in man), 1))
