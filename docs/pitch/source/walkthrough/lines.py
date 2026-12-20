"""Narration for the product walkthrough video; generates one WAV per line + manifest.json."""
import json, re, sys
import soundfile as sf
from kokoro_onnx import Kokoro

OUT = "/tmp/claude-0/s/512451722531/scratchpad/product/audio/"
LINES = [
    "This is Kavach AI, a trust layer for Paytm. It has two parts: Check Before You Pay, and Fix My Transaction.",
    "Nothing is analysed until the user agrees, as India's data protection law requires. So first, I tick the consent box.",
    "Let's try a classic scam. A buyer on OLX sends a QR code, and says: enter your UPI PIN to receive nine thousand five hundred rupees.",
    "Kavach says high risk, ninety-nine out of a hundred. Your UPI PIN is only ever needed to send money, never to receive it. And this UPI ID already has thirty-seven fraud reports.",
    "Before any AI sees the message, Kavach masks personal data, like this phone number. Below are the payment details it pulled out of the QR code.",
    "And it explains itself. How Kavach decided lists every check it ran, and what each one found.",
    "The same result is available in Hinglish, Hindi and Kannada. Here it is in Hinglish.",
    "Next, a fake KYC message. Kavach masks the PAN number, spots the shortened link and the app download, and flags a remote access scam.",
    "Not everything is a scam. A QR code from a verified kirana store comes back safe.",
    "But if someone edits that same QR to show a different name, Kavach notices that it doesn't match the registered merchant.",
    "If the user has already paid, one click opens the dispute flow, with the details carried over.",
    "Fix My Transaction starts from the Paytm passbook. First: money was debited, but the shop never received it.",
    "Kavach sees a technical failure. No police complaint is needed: NPCI reverses it automatically within one working day, and if the bank is late, it owes the user a hundred rupees a day.",
    "Now a merchant's problem: a customer shows a fake payment screenshot. Kavach tells the shopkeeper to check the settlement ledger before handing over the goods.",
    "And the worst case: money taken after the user installed an app from WhatsApp.",
    "This is critical. Kavach finds the transaction, sees that the receiving UPI ID has twelve fraud reports, and tells the user to call 1930 within the golden hour.",
    "The cybercrime report is already filled in. One click copies it.",
    "Finally, the user submits a tracked ticket, and can follow every step on its timeline.",
    "Everything works even without the AI model, and gives the same answer every time. That's Kavach AI: trust you can see, before and after you pay.",
]
RESPELL = [
    (r"\bKavach\b", "Kuh-vutch"), (r"\bPaytm\b", "Pay T M"), (r"\bUPI ID\b", "U P I I D"), (r"\bUPI PIN\b", "U P I pin"),
    (r"\bUPI\b", "U P I"), (r"\b1930\b", "nineteen thirty"), (r"\bKYC\b", "K Y C"), (r"\bQR\b", "Q R"),
    (r"\bOLX\b", "O L X"), (r"\bPAN\b", "pan"), (r"\bNPCI\b", "N P C I"), (r"\bkirana\b", "kiraana"),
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
