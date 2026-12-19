"""
Makes Nomi's sound effects from scratch (sine tones, shaped noise), so they are original and
free to ship under the project's licence. Run from the repo root:

    python3 tools/make_sounds.py

Writes short mono 16-bit WAV files to app/src/main/res/raw/sfx_*.wav.
"""
import os
import wave

import numpy as np

RATE = 22050
OUT = os.path.join("app", "src", "main", "res", "raw")
rng = np.random.default_rng(7)  # same noise every run, so the files don't change needlessly


def t(seconds):
    return np.arange(int(RATE * seconds)) / RATE


def env(n, attack=0.005, decay=6.0):
    """Quick rise, then an exponential fall: a soft, plucky shape."""
    x = np.arange(n) / RATE
    a = np.clip(x / attack, 0, 1)
    return a * np.exp(-decay * x)


def tone(freq, seconds, decay=8.0, harmonics=(1.0, 0.25, 0.08), vibrato=0.0):
    x = t(seconds)
    f = freq * (1 + vibrato * np.sin(2 * np.pi * 9 * x))
    phase = 2 * np.pi * np.cumsum(f) / RATE
    wave_ = sum(h * np.sin((i + 1) * phase) for i, h in enumerate(harmonics))
    return wave_ * env(len(x), decay=decay)


def sweep(f0, f1, seconds, decay=10.0):
    x = t(seconds)
    f = np.geomspace(f0, f1, len(x))
    phase = 2 * np.pi * np.cumsum(f) / RATE
    return (np.sin(phase) + 0.2 * np.sin(2 * phase)) * env(len(x), decay=decay)


def noise(seconds, lo=0.02, hi=0.25, shape="hump"):
    """Filtered noise (a moving-average band) for whooshes and rattles."""
    n = int(RATE * seconds)
    w = rng.standard_normal(n)
    smooth = np.convolve(w, np.ones(int(1 / hi)) / int(1 / hi), mode="same")
    rough = np.convolve(w, np.ones(int(1 / lo)) / int(1 / lo), mode="same")
    band = smooth - rough
    x = np.linspace(0, 1, n)
    shape_ = np.sin(np.pi * x) ** 2 if shape == "hump" else np.exp(-8 * x)
    return band * shape_


def gap(seconds):
    return np.zeros(int(RATE * seconds))


def seq(*parts):
    return np.concatenate(parts)


def mix(a, b, at=0.0):
    start = int(RATE * at)
    out = np.zeros(max(len(a), start + len(b)))
    out[: len(a)] += a
    out[start : start + len(b)] += b
    return out


def save(name, x, level=0.5):
    x = x / (np.max(np.abs(x)) or 1) * level
    fade = min(len(x), int(RATE * 0.01))
    x[-fade:] *= np.linspace(1, 0, fade)  # no click at the end
    data = (x * 32767).astype("<i2").tobytes()
    with wave.open(os.path.join(OUT, f"sfx_{name}.wav"), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(data)


C6, E6, G6, C7 = 1046.5, 1318.5, 1568.0, 2093.0

save("open", sweep(420, 880, 0.09, decay=18), 0.35)                       # the panel pops up
save("close", sweep(760, 380, 0.09, decay=18), 0.3)                       # and tucks away
save("nom", seq(tone(520, 0.07, 30, vibrato=0.04), gap(0.03), tone(640, 0.09, 26, vibrato=0.04)), 0.45)  # saved: nom-nom
save("done", mix(tone(C6, 0.35, 9), tone(G6, 0.35, 8), at=0.07), 0.42)   # ticked off: a bright ding-ding
save("undone", tone(587, 0.18, 14), 0.3)                                 # unticked: one soft note
save("delete", noise(0.2, shape="hump") + 0.3 * sweep(500, 220, 0.2, 14), 0.35)  # a soft swish away
save("undo", seq(tone(660, 0.06, 30), tone(880, 0.08, 24)), 0.32)         # back again
save("coin", seq(tone(988, 0.07, 18, (1, 0.5, 0.25)), tone(1319, 0.3, 9, (1, 0.5, 0.25))), 0.38)  # money
save("send", mix(noise(0.25) * 0.8, sweep(400, 1600, 0.25, 6) * 0.6) , 0.35)  # shared: whoosh up
save("putoff", seq(tone(784, 0.1, 18), tone(587, 0.16, 12)), 0.32)        # later: down two notes
save("listen", sweep(500, 1000, 0.12, 12), 0.35)                          # starts listening
save("shake", seq(*[seq(noise(0.025, lo=0.01, hi=0.5, shape="decay"), gap(0.03)) for _ in range(4)]), 0.35)  # rattle
save("dock", sweep(700, 300, 0.18, 9) * 0.8 + noise(0.18) * 0.3, 0.3)     # slides into the edge
save("unlock", mix(noise(0.03, lo=0.01, hi=0.5, shape="decay"), tone(E6, 0.22, 12), at=0.02), 0.33)  # unlocked
save("allclear", seq(tone(C6, 0.12, 14), tone(E6, 0.12, 14), tone(G6, 0.12, 14), tone(C7, 0.4, 7)), 0.4)  # everything done
print("sounds written to", OUT)
