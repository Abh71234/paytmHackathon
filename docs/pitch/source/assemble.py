"""Assembles the pitch video: narrated slides + the live demo recording in place of slide 8."""
import json, subprocess, os

V = "/tmp/claude-0/s/512451722531/scratchpad/video/"
DECK_PDF = "/tmp/claude-0/s/512451722531/scratchpad/deck/Kavach-AI-Pitch.pdf"
SEG = V + "seg/"
OUT = V + "Kavach-AI-Pitch-Video.mp4"
DEMO_SLIDE = 8
LEAD, TAIL, FADE = 0.5, 0.8, 0.25
ENC = ["-c:v", "libx264", "-preset", "medium", "-crf", "20", "-pix_fmt", "yuv420p", "-r", "30",
       "-c:a", "aac", "-b:a", "160k", "-ar", "48000", "-ac", "2"]


def run(cmd):
    subprocess.run(cmd, check=True, stdout=subprocess.DEVNULL, stderr=subprocess.PIPE)


def dur(path):
    return float(subprocess.check_output(["ffprobe", "-v", "error", "-show_entries", "format=duration",
                                          "-of", "csv=p=0", path]).decode().strip())


os.makedirs(SEG, exist_ok=True)
run(["pdftoppm", "-png", "-scale-to-x", "1920", "-scale-to-y", "1080", DECK_PDF, SEG + "slide"])
manifest = json.load(open(V + "audio/manifest.json"))
segments = []

for s in manifest["slides"]:
    i = s["slide"]
    if i == DEMO_SLIDE:
        # Live demo: recording scaled to 1080p, narration lines placed at the recorded times.
        tl = json.load(open(V + "timeline.json"))
        total = dur(V + "demo.webm")
        inputs, filters = ["-i", V + "demo.webm"], []
        for k, (line, d) in enumerate(zip(tl["lines"], manifest["demo"])):
            inputs += ["-i", d["wav"]]
            ms = int(line["start"] * 1000)
            filters.append(f"[{k + 1}:a]aresample=48000,adelay={ms}|{ms}[a{k}]")
        n = len(tl["lines"])
        mix = "".join(f"[a{k}]" for k in range(n)) + f"amix=inputs={n}:normalize=0,apad,atrim=0:{total:.2f}[aout]"
        vf = (f"[0:v]scale=1920:1080:flags=lanczos,fps=30,format=yuv420p,"
              f"fade=t=in:st=0:d={FADE},fade=t=out:st={total - FADE:.2f}:d={FADE}[vout]")
        out = SEG + f"seg-{i:02d}.mp4"
        run(["ffmpeg", "-y", *inputs, "-filter_complex", ";".join(filters + [mix, vf]),
             "-map", "[vout]", "-map", "[aout]", *ENC, "-t", f"{total:.2f}", out])
        segments.append(out)
        continue
    img = SEG + f"slide-{i:02d}.png"
    length = LEAD + s["seconds"] + TAIL
    ms = int(LEAD * 1000)
    out = SEG + f"seg-{i:02d}.mp4"
    vf = f"format=yuv420p,fade=t=in:st=0:d={FADE},fade=t=out:st={length - FADE:.2f}:d={FADE}"
    af = f"aresample=48000,adelay={ms}|{ms},apad,atrim=0:{length:.2f}"
    run(["ffmpeg", "-y", "-loop", "1", "-framerate", "30", "-i", img, "-i", s["wav"],
         "-vf", vf, "-af", af, *ENC, "-tune", "stillimage", "-t", f"{length:.2f}", out])
    segments.append(out)
    print("segment", i, round(length, 1), "s")

with open(SEG + "list.txt", "w") as f:
    for p in segments:
        f.write(f"file '{p}'\n")
run(["ffmpeg", "-y", "-f", "concat", "-safe", "0", "-i", SEG + "list.txt", "-c", "copy", "-movflags", "+faststart", OUT])
print("wrote", OUT, round(dur(OUT), 1), "s")
