"""Assembles the product walkthrough: title card + narrated screen recording with subtitles + end card."""
import json, re, subprocess
from PIL import Image, ImageDraw, ImageFont

P = "/tmp/claude-0/s/512451722531/scratchpad/product/"
OUT = P + "Kavach-AI-Product-Walkthrough.mp4"
ENC = ["-c:v", "libx264", "-preset", "medium", "-crf", "18", "-pix_fmt", "yuv420p", "-r", "30",
       "-c:a", "aac", "-b:a", "160k", "-ar", "48000", "-ac", "2"]
FONT = "/usr/share/fonts/opentype/inter/Inter-"


def run(cmd):
    subprocess.run(cmd, check=True, stdout=subprocess.DEVNULL, stderr=subprocess.PIPE)


def dur(path):
    return float(subprocess.check_output(["ffprobe", "-v", "error", "-show_entries", "format=duration",
                                          "-of", "csv=p=0", path]).decode())


def card(path, title, sub, foot):
    im = Image.new("RGB", (1920, 1080), (0, 43, 92))
    d = ImageDraw.Draw(im)
    cx, cy, r = 1600, 300, 150
    d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=(0, 166, 219))
    sh = [(0, -95), (75, -65), (68, 30), (0, 95), (-68, 30), (-75, -65)]
    d.polygon([(cx + x, cy + y) for x, y in sh], fill=(255, 255, 255))
    d.polygon([(cx, cy - 70), (cx + 52, cy - 48), (cx + 47, cy + 22), (cx, cy + 68)], fill=(0, 166, 219))
    d.text((180, 480), title, font=ImageFont.truetype(FONT + "Bold.otf", 120), fill=(255, 255, 255))
    d.text((184, 640), sub, font=ImageFont.truetype(FONT + "Regular.otf", 44), fill=(154, 220, 243))
    d.text((184, 880), foot, font=ImageFont.truetype(FONT + "Regular.otf", 32), fill=(154, 220, 243))
    im.save(path)


def still(img, seconds, out):
    run(["ffmpeg", "-y", "-loop", "1", "-framerate", "30", "-i", img, "-f", "lavfi", "-i", "anullsrc=r=48000:cl=stereo",
         "-vf", f"format=yuv420p,fade=t=in:st=0:d=0.4,fade=t=out:st={seconds - 0.4}:d=0.4", *ENC,
         "-tune", "stillimage", "-t", str(seconds), out])


def ts(t):
    h, rem = divmod(t, 3600)
    m, s = divmod(rem, 60)
    return f"{int(h):02d}:{int(m):02d}:{s:06.3f}".replace(".", ",")


def chunks(text, limit=88):
    parts, cur = [], ""
    for piece in re.split(r"(?<=[.:,?!])\s+", text):
        if cur and len(cur) + 1 + len(piece) > limit:
            parts.append(cur)
            cur = piece
        else:
            cur = (cur + " " + piece).strip()
    if cur:
        parts.append(cur)
    return parts


man = json.load(open(P + "audio/manifest.json"))
tl = json.load(open(P + "timeline.json"))["lines"]
total = dur(P + "walkthrough.webm")

# Subtitles: each narration line split into short cues, timed by character share.
srt, n = [], 1
for line, m in zip(tl, man):
    parts = chunks(m["text"])
    t = line["start"]
    weight = sum(len(p) for p in parts)
    for p in parts:
        d = m["seconds"] * len(p) / weight
        srt.append(f"{n}\n{ts(t)} --> {ts(t + d)}\n{p}\n")
        n += 1
        t += d
open(P + "walkthrough.srt", "w").write("\n".join(srt))

# Main segment: recording + narration lines at their recorded start times + burned subtitles.
inputs, filters = ["-i", P + "walkthrough.webm"], []
for k, (line, m) in enumerate(zip(tl, man)):
    inputs += ["-i", m["wav"]]
    ms = int(line["start"] * 1000)
    filters.append(f"[{k + 1}:a]aresample=48000,adelay={ms}|{ms}[a{k}]")
mix = "".join(f"[a{k}]" for k in range(len(man))) + \
      f"amix=inputs={len(man)}:normalize=0,apad,atrim=0:{total:.2f},loudnorm=I=-16:TP=-1.5:LRA=11,aresample=48000[aout]"
style = ("FontName=Inter,FontSize=14,Bold=1,PrimaryColour=&H00FFFFFF,OutlineColour=&H28000000,BackColour=&H28000000,"
         "BorderStyle=3,Outline=8,Shadow=0,MarginV=22")
vf = (f"[0:v]fps=30,format=yuv420p,subtitles={P}walkthrough.srt:force_style='{style}',"
      f"fade=t=in:st=0:d=0.4,fade=t=out:st={total - 0.4:.2f}:d=0.4[vout]")
run(["ffmpeg", "-y", *inputs, "-filter_complex", ";".join(filters + [mix, vf]),
     "-map", "[vout]", "-map", "[aout]", *ENC, "-t", f"{total:.2f}", P + "main.mp4"])

card(P + "intro.png", "Kavach AI", "Product walkthrough: Check Before You Pay  ·  Fix My Transaction",
     "Team Kavach  ·  Abhishek Agarwal, Manish Singh  ·  Paytm Build for India AI Hackathon")
card(P + "outro.png", "Kavach AI", "Trust you can see, before and after you pay",
     "Team Kavach  ·  Abhishek Agarwal, Manish Singh")
still(P + "intro.png", 3.0, P + "intro.mp4")
still(P + "outro.png", 3.5, P + "outro.mp4")

with open(P + "list.txt", "w") as f:
    for s in ("intro", "main", "outro"):
        f.write(f"file '{P}{s}.mp4'\n")
run(["ffmpeg", "-y", "-f", "concat", "-safe", "0", "-i", P + "list.txt", "-c", "copy", "-movflags", "+faststart", OUT])
print("wrote", OUT, round(dur(OUT), 1), "s")
