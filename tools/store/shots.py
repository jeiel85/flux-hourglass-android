"""스토어 그림과 README 그림을 만든다. 앱의 셰이더로 그린 유리(tools/glass/preview.py) 위에 앱의 글자와 단추(StoreFaces.kt)를 그대로 얹는다.
먼저 STORE_FACES=<폴더>를 주고 단위 시험 StoreFaces를 돌린 뒤:
  python tools/store/shots.py <그 폴더>"""
import math, os, pathlib, subprocess, sys, tempfile
import numpy as np
from PIL import Image
sys.stdout.reconfigure(encoding='utf8')
ROOT = pathlib.Path(__file__).resolve().parents[2]
STORE = ROOT / 'play_store'


def sand(now, total, kind=0, **more):
    """Scene.kt와 같은 셈: 시간에 맞는 모래의 양, 초마다 지나가는 수, 줄기의 굵기."""
    pitch = 0.0115 if kind == 1 else 0.00465; full = round(0.4325 / pitch ** 2)
    fill = min(1, 0.25 * total / 10 if total <= 10 else 0.25 + 0.75 * math.log(total / 10) / math.log(360))
    n = round(full * fill); rate = n / total
    o = dict(n=n, pitch=pitch, kind=kind, rate=round(rate, 2), run=8, left=round(now / total + rate * 8 / n, 4), flow=round(min(0.62, max(0.12, 0.10 + 0.42 * math.log10(1 + rate) / 2.7)), 3))
    return {**o, **more}


def lying(w, h):
    """일시 정지했을 때의 유리 크기(Scene.fit)."""
    unit = min(0.5 / 1.03, w / h / 2 / 0.455); return round(min(w / h / 2 / (1.03 * unit), 0.5 / (0.455 * unit)) * 0.94, 4)


def scenes(w, h):
    return {
        'running': sand(771, 1500),
        'setup': sand(0, 1500, left=0, rate=0, flow=0),
        'sea': sand(218, 300, 2),
        'tilt': sand(95, 180, to=24, ease=0.8, lx=-0.57),
        'ember': sand(402, 600, 3),
        'paused': sand(1934, 3600, rate=0, flow=0, to=90, turn=-90, ease=1, run=12, zoom=lying(w, h)),
        'day': sand(156, 300, 1, room='day'),
    }


def glass(out, size, *shots):
    args = [','.join(f'{k}:{v}' for k, v in s.items()) for s in shots]
    subprocess.run([sys.executable, ROOT / 'tools/glass/preview.py', out, '%dx%d' % size, *args], check=True, stdout=subprocess.DEVNULL, env={**os.environ, 'PYTHONUTF8': '1'})
    im = Image.open(out).convert('RGB'); return [im.crop((i * size[0], 0, (i + 1) * size[0], size[1])) for i in range(len(shots))]


def lay(back, path, size):
    """검은 바탕과 흰 바탕에 찍은 두 장에서 비치는 정도를 구해 유리 그림 위에 얹는다."""
    k, w = (np.asarray(Image.open(f'{path}-{t}.png').convert('RGB').crop((0, 0, *size)), float) for t in 'kw')
    return Image.fromarray((k + np.asarray(back, float) * np.clip((w - k) / 255, 0, 1)).clip(0, 255).round().astype('uint8'))


def main():
    faces = pathlib.Path(sys.argv[1]); made = {}
    with tempfile.TemporaryDirectory() as t:
        t = pathlib.Path(t)
        for form, size in (('phone', (1080, 2340)), ('tablet10', (1600, 2560))):
            all = scenes(*size); names = list(all) if form == 'phone' else ['running', 'setup', 'sea', 'paused']
            for at in range(0, len(names), 2):
                part = names[at:at + 2]
                for name, back in zip(part, glass(t / 'g.png', size, *[all[n] for n in part])):
                    for lang in ('ko-KR', 'en-US'):
                        im = lay(back, faces / f'{form}-{lang}-{name}', size)
                        out = STORE / 'screenshots' / lang / form / f'{names.index(name) + 1:02d}-{name}.png'; out.parent.mkdir(parents=True, exist_ok=True); im.save(out, optimize=True); made[form, lang, name] = im; print(out.relative_to(ROOT))
        glass(t / 'f.png', (1024, 500), dict(left=0.45, run=10, to=90, turn=-90, ease=1, rate=0, flow=0, zoom=2))[0].save(STORE / 'graphics/feature-graphic.png', optimize=True)
    # README 첫 그림: 고르기, 재기, 멈추기
    w, h, gap = 400, 867, 20; row = Image.new('RGB', (3 * w + 2 * gap, h), (255, 255, 255)); row.putalpha(0)
    for i, n in enumerate(('setup', 'running', 'paused')): row.paste(made['phone', 'en-US', n].resize((w, h), Image.LANCZOS), (i * (w + gap), 0))
    row.save(ROOT / 'docs/assets/setup.png', optimize=True)


main()
