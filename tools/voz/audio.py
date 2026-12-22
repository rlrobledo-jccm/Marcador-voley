"""Genera audio de prueba con voces sintéticas (Piper) para medir el reconocimiento de órdenes.

Cada .wav es una grabación continua (órdenes y frases que no lo son, separadas por pausas) y su
.txt dice en qué segundo empieza y acaba cada cosa y qué orden se espera («-» = ninguna).
Son voces sintéticas y ruido fabricado: sirve para ajustar y comparar, no sustituye a un pabellón.
"""
import subprocess, sys, wave
from pathlib import Path
import numpy as np
from piper import PiperVoice, SynthesisConfig

OUT = Path(sys.argv[1]); OUT.mkdir(parents=True, exist_ok=True)
VOICES = {"es_ES-davefx-medium": [None], "es_ES-carlfm-x_low": [None], "es_ES-sharvard-medium": [0, 1],
          "es_MX-ald-medium": [None], "es_MX-claude-high": [None], "es_AR-daniela-high": [None]}
CMDS = ["local", "visitante", "deshacer", "graba", "pausa"]
# Frases con palabras clave dentro, y palabras parecidas que NO están en la lista de VoiceWords.
NEG = ["vamos equipo", "muy bien, muy bien", "el equipo local saca ahora", "venga, a por ellos", "esto graba solo",
       "qué buen saque", "los visitantes van ganando", "haz una pausa", "genial", "normal", "legal", "cristal",
       "metal", "visitantes", "elegante", "gigante", "deshace", "vencer", "crecer", "grabas", "raba", "pausado",
       "aplauso", "fuera, fuera", "ha entrado", "toma ya", "cuánto van", "veinticuatro a veintidós",
       "árbitro", "cámbiate de campo", "nacional", "volante"]
SR = 16000
rng = np.random.default_rng(1)

def synth(voice, sid, text, speed):
    cfg = SynthesisConfig(speaker_id=sid, length_scale=speed)
    pcm = b"".join(c.audio_int16_bytes for c in voice.synthesize(text, syn_config=cfg))
    r = subprocess.run(["ffmpeg", "-v", "error", "-f", "s16le", "-ar", str(voice.config.sample_rate), "-ac", "1", "-i", "-",
                        "-f", "s16le", "-ar", str(SR), "-"], input=pcm, capture_output=True, check=True)
    x = np.frombuffer(r.stdout, np.int16).astype(np.float32)
    return x / max(1, np.abs(x).max()) * 12000

def narrow(x):
    """Canal de voz de los auriculares antiguos: 8 kHz, banda 300-3400 Hz."""
    r = subprocess.run(["ffmpeg", "-v", "error", "-f", "s16le", "-ar", str(SR), "-ac", "1", "-i", "-", "-af",
                        "highpass=f=300,lowpass=f=3400,aresample=8000,aresample=16000", "-f", "s16le", "-"],
                       input=x.clip(-32767, 32767).astype(np.int16).tobytes(), capture_output=True, check=True)
    return np.frombuffer(r.stdout, np.int16).astype(np.float32)

def save(name, x, marks):
    with wave.open(str(OUT / f"{name}.wav"), "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
        w.writeframes(x.clip(-32767, 32767).astype(np.int16).tobytes())
    (OUT / f"{name}.txt").write_text("".join(f"{a:.2f}\t{b:.2f}\t{k}\t{t}\n" for a, b, k, t in marks), encoding="utf-8")

tracks, chatter = [], []
for name, sids in VOICES.items():
    v = PiperVoice.load(f"{sys.argv[2]}/{name}.onnx")
    for sid in sids:
        items = [(c, c, s) for c in CMDS for s in (0.8, 1.0, 1.25)] + [("-", t, 1.0) for t in NEG]
        rng.shuffle(items)
        parts, marks, pos = [np.zeros(SR)], [], SR
        for key, text, speed in items:
            a = synth(v, sid, text, float(speed)); gap = np.zeros(int(SR * rng.uniform(1.6, 2.4)))
            marks.append((pos / SR, (pos + len(a)) / SR, key, text)); parts += [a, gap]; pos += len(a) + len(gap)
            if key == "-": chatter.append(a)
        tracks.append((f"{name}{'' if sid is None else sid}", np.concatenate(parts), marks))

def babble(n):
    """Murmullo de público: muchas frases a la vez, más ruido de fondo grave."""
    out = np.zeros(n, np.float32)
    for _ in range(14):
        i = int(rng.integers(0, n))
        while i < n:
            a = chatter[int(rng.integers(len(chatter)))]; m = min(len(a), n - i)
            out[i:i + m] += a[:m] * rng.uniform(.3, 1); i += m + int(rng.integers(0, SR))
    w = np.cumsum(rng.standard_normal(n)).astype(np.float32); w -= np.convolve(w, np.ones(400) / 400, "same")
    return out / out.std() + 0.5 * w / w.std()

for name, x, marks in tracks:
    voiced = np.concatenate([x[int(a * SR):int(b * SR)] for a, b, _, _ in marks]).std()
    noise = babble(len(x))
    noise /= noise.std()
    for snr in (None, 15, 10, 5):
        y = x if snr is None else x + noise * voiced / 10 ** (snr / 20)
        tag = "limpio" if snr is None else f"ruido{snr:02d}dB"
        save(f"{tag}-16k__{name}", y, marks); save(f"{tag}-08k__{name}", narrow(y), marks)
# Diez minutos de solo público, fuerte, sin ninguna orden.
save("solo-publico__x", babble(SR * 600) * 3000, [])
