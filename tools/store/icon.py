"""앱 아이콘을 만든다. 그림은 앱과 같은 셰이더로 뽑는다:
  python tools/glass/preview.py icon.png 1080x1080 left:0.5,run:3,zoom:0.655,flow:0.9,n:12000,pitch:0.0060,rate:100
  python tools/store/icon.py icon.png"""
import pathlib, sys
from PIL import Image, ImageDraw
ROOT = pathlib.Path(__file__).resolve().parents[2]; RES = ROOT / 'app/src/main/res'
im = Image.open(sys.argv[1]).convert('RGB'); n = im.width; seen = im.crop((n // 6, n // 6, n - n // 6, n - n // 6))   # 108dp 가운데 보이는 72dp
(RES / 'drawable-nodpi').mkdir(exist_ok=True); im.resize((648, 648), Image.LANCZOS).save(RES / 'drawable-nodpi/ic_launcher_scene.webp', quality=88)
for d, s in {'mdpi': 48, 'hdpi': 72, 'xhdpi': 96, 'xxhdpi': 144, 'xxxhdpi': 192}.items():
    for name, r in (('ic_launcher', .2), ('ic_launcher_round', .5)):
        m = Image.new('L', (s * 4, s * 4)); ImageDraw.Draw(m).rounded_rectangle((0, 0, s * 4 - 1, s * 4 - 1), s * 4 * r, 255); o = seen.resize((s, s), Image.LANCZOS).convert('RGBA'); o.putalpha(m.resize((s, s), Image.LANCZOS))
        for old in (RES / f'mipmap-{d}').glob(name + '.*'): old.unlink()
        o.save(RES / f'mipmap-{d}/{name}.webp', quality=90)
seen.resize((512, 512), Image.LANCZOS).save(ROOT / 'play_store/graphics/icon-512.png')
