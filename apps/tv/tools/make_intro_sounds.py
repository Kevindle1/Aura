#!/usr/bin/env python3
"""
Sons d'ouverture d'AURA, synthétisés de zéro (aucun enregistrement, aucune mélodie existante).

- intro_fun.wav     : « ta-dam » version prout : un coup bref, puis un long prout qui descend
                      et finit en petit couinement, conclu par un « pling » d'accord majeur.
- intro_elegant.wav : coup sourd feutré puis accord majeur aérien qui s'ouvre.

Usage : python3 apps/tv/tools/make_intro_sounds.py  (écrit dans apps/tv/app/src/main/res/raw/)
Déterministe (graine fixe) : relancer le script redonne exactement les mêmes fichiers.
"""
import os
import wave

import numpy as np

SR = 22050
rng = np.random.default_rng(20261213)
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "res", "raw")


def lowpass(x, cutoff):
    """Filtre passe-bas résonant (variable d'état), coupure variable (tableau ou scalaire)."""
    cutoff = np.broadcast_to(np.asarray(cutoff, dtype=float), x.shape)
    y = np.zeros_like(x)
    lp = bp = 0.0
    q = 0.35
    for i in range(len(x)):
        f = 2 * np.sin(np.pi * min(cutoff[i], SR / 6) / SR)
        lp += f * bp
        hp = x[i] - lp - q * bp
        bp += f * hp
        y[i] = lp
    return y


def smooth_noise(n, hz):
    """Bruit lent normalisé (≈ ±1) pour les instabilités naturelles."""
    s = lowpass(rng.standard_normal(n), hz)
    return s / (np.max(np.abs(s)) + 1e-9)


def envelope(n, attack, release):
    t = np.arange(n) / SR
    return np.minimum(1.0, t / max(attack, 1e-4)) * np.clip((n / SR - t) / max(release, 1e-4), 0, 1)


def prout(duration, f_start, f_end, flutter=30.0, squeak=0.0, wet=0.6):
    """Bourdonnement de lèvres : train d'impulsions instable, battement irrégulier, résonance grave."""
    n = int(duration * SR)
    t = np.arange(n) / SR
    k = t / duration
    f0 = f_start * (f_end / f_start) ** k
    if squeak > 0:  # couinement final qui remonte
        tail = np.clip((k - (1 - squeak)) / squeak, 0, 1)
        f0 = f0 * (1 + 1.6 * tail ** 2)
    f0 = f0 * (1 + 0.06 * smooth_noise(n, 40))
    phase = np.cumsum(f0) / SR
    pulse = phase % 1.0
    buzz = np.where(pulse < 0.18, 1.0, -0.22) + 0.25 * (2 * pulse - 1)
    if flutter > 0:  # battement des « lèvres » autour de `flutter` Hz
        fl = flutter * (1 + 0.35 * smooth_noise(n, 8))
        flap = 0.55 + 0.45 * np.sin(2 * np.pi * np.cumsum(fl) / SR)
    else:
        flap = np.ones(n)
    sig = (buzz + 0.18 * rng.standard_normal(n)) * flap
    cutoff = 260 + 520 * wet * (1 - 0.5 * k)
    if squeak > 0:
        cutoff = cutoff + 900 * np.clip((k - (1 - squeak)) / squeak, 0, 1)
    return lowpass(sig, cutoff) * envelope(n, 0.012, 0.06)


def bell_chord(duration, freqs, gain=0.25, attack=0.004):
    n = int(duration * SR)
    t = np.arange(n) / SR
    out = np.zeros(n)
    for i, f in enumerate(freqs):
        for h, a in ((1, 1.0), (2.01, 0.35), (3.02, 0.12)):
            out += a / (i + 1) ** 0.3 * np.sin(2 * np.pi * f * h * t) * np.exp(-t * (2.2 + h))
    return gain * out / len(freqs) * np.minimum(1, t / attack)


def place(track, clip, at):
    i = int(at * SR)
    end = min(len(track), i + len(clip))
    track[i:end] += clip[: end - i]


def reverb(x, mix=0.18):
    out = x.copy()
    for d, g in ((0.031, 0.5), (0.047, 0.4), (0.071, 0.3), (0.113, 0.22), (0.167, 0.15)):
        k = int(d * SR)
        out[k:] += g * mix * x[:-k]
    return out


def normalize(x, peak_db=-3.0):
    x = x - np.mean(x)
    fade = int(0.05 * SR)
    x[-fade:] *= np.linspace(1, 0, fade)
    return x / np.max(np.abs(x)) * 10 ** (peak_db / 20)


def write(name, x):
    os.makedirs(OUT, exist_ok=True)
    data = (np.clip(x, -1, 1) * 32767).astype("<i2")
    with wave.open(os.path.join(OUT, name), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(data.tobytes())


def fun():
    track = np.zeros(int(2.6 * SR))
    place(track, 1.0 * prout(0.20, 140, 115, flutter=0, wet=0.9), 0.05)                # « ta » : pt !
    place(track, 1.1 * prout(1.15, 125, 68, flutter=26, squeak=0.16, wet=0.7), 0.42)   # « daaam » : prrrouuuït
    place(track, bell_chord(1.0, [523.25, 659.25, 783.99, 1046.5], gain=0.9), 1.62)    # pling (do majeur)
    return normalize(reverb(track))


def elegant():
    n = int(2.8 * SR)
    t = np.arange(n) / SR
    thump = np.sin(2 * np.pi * (55 + 40 * np.exp(-t * 18)) * t) * np.exp(-t * 6) * 1.2
    chord = np.zeros(n)
    for f in (110.0, 164.81, 220.0, 277.18, 329.63, 440.0):
        for det in (-0.6, 0.6):
            chord += np.sin(2 * np.pi * (f + det) * t + rng.uniform(0, 6.28))
    swell = np.clip((t - 0.25) / 0.9, 0, 1) ** 1.5 * np.exp(-np.clip(t - 1.4, 0, None) * 1.6)
    chord = lowpass(chord * swell, 900 + 2600 * np.clip((t - 0.25) / 1.2, 0, 1))
    return normalize(reverb(thump + 0.18 * chord, mix=0.3))


if __name__ == "__main__":
    write("intro_fun.wav", fun())
    write("intro_elegant.wav", elegant())
    print("ok")
