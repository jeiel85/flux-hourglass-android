"""끝을 알리는 유리 소리를 만든다. 유리를 가볍게 세 번 두드린 소리이고, 남의 음원은 쓰지 않는다.
쓰는 법: python tools/sound/chime.py   (ffmpeg가 PATH에 있어야 한다)"""
import pathlib, subprocess, tempfile, wave
import numpy as np
RATE = 44100; LONG = 4.2
OUT = pathlib.Path(__file__).resolve().parents[2] / 'app/src/main/res/raw/chime.ogg'
rnd = np.random.default_rng(7); t = np.arange(int(RATE * LONG)) / RATE; out = np.zeros_like(t)


def strike(at, pitch, loud):
    """유리잔의 울림: 배음이 정수배가 아니고, 높은 것일수록 빨리 사그라든다. 아주 가까운 두 음이 겹쳐 천천히 일렁인다."""
    s = np.clip(t - at, 0, None); on = t >= at
    for ratio, level, fade in ((1, 1, 1.05), (2.32, .42, .62), (4.25, .22, .34), (6.63, .10, .19), (9.38, .05, .11)):
        for off in (-.0011, .0013): out[on] += (loud * level * .5 * np.exp(-s / fade) * np.sin(2 * np.pi * pitch * ratio * (1 + off) * s + ratio))[on]
    tap = rnd.standard_normal(len(t)) * np.exp(-s / .0025) * .22 * loud; out[on] += tap[on]


for at, pitch, loud in ((.0, 1174.66, .8), (.27, 1567.98, .75), (.54, 1174.66 * 1.5 * 4 / 3, .9)): strike(at, pitch, loud)
out *= np.minimum(1, t / .002) * np.clip((LONG - t) / .25, 0, 1); out *= .82 / np.abs(out).max()
with tempfile.TemporaryDirectory() as d:
    w = pathlib.Path(d) / 'a.wav'
    with wave.open(str(w), 'wb') as f: f.setnchannels(1); f.setsampwidth(2); f.setframerate(RATE); f.writeframes((out * 32767).astype('<i2').tobytes())
    # ANDROID_LOOP=false: 알림이 소리를 스스로 되풀이하지 않게 한다. 되풀이할지는 앱이 정한다.
    subprocess.run(['ffmpeg', '-loglevel', 'error', '-y', '-i', w, '-c:a', 'libvorbis', '-q:a', '5', '-metadata', 'ANDROID_LOOP=false', '-metadata', 'title=Glass chime', OUT], check=True)
print(OUT.stat().st_size, '바이트, 실효값', round(float(np.sqrt((out ** 2).mean())), 3))
