"""Regenerate the original soft case effects. No samples or external dependencies."""
import argparse
import math
from pathlib import Path
import random
import struct
import wave

RATE = 22050

def emit(destination, name, close):
    rng = random.Random(1003 if close else 1004)
    seconds = 0.22 if close else 0.26
    filtered = 0.0
    audio = []
    for i in range(round(seconds * RATE)):
        t = i / RATE
        filtered = 0.83 * filtered + 0.17 * rng.uniform(-1, 1)
        attack = min(1, t / (0.008 if close else 0.035))
        if close:
            envelope = attack * math.exp(-36 * t)
            body = sum(weight * math.sin(math.tau * hz * t) for hz, weight in ((89, .42), (146, .34), (218, .11)))
            value = envelope * (body * .55 + filtered * .27)
        else:
            envelope = math.sin(math.pi * t / seconds) ** 2
            body = .025 * math.sin(math.tau * 109 * t)
            value = envelope * (filtered * .27 + body)
        audio.append(value * min(1, (seconds - t) / .014))
    peak = max(map(abs, audio))
    amplitude = .32 if close else .19
    with wave.open(str(destination / name), 'wb') as w:
        w.setparams((1, 2, RATE, 0, 'NONE', 'not compressed'))
        w.writeframes(struct.pack(f'<{len(audio)}h', *(round(s / peak * amplitude * 32767) for s in audio)))

if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('raw_dir', type=Path)
    target = parser.parse_args().raw_dir
    target.mkdir(parents=True, exist_ok=True)
    emit(target, 'case_slide.wav', close=False)
    emit(target, 'case_close.wav', close=True)
