"""Pretendard 가변 글꼴에서 앱이 쓰는 글자만 잘라 낸다.
쓰는 법: python tools/fonts/make.py <PretendardVariable.ttf 경로>
  digits_thin.ttf 목 양옆의 큰 숫자, text_regular.ttf·text_medium.ttf 나머지 글. 문구(values*/strings.xml)를 바꾸면 다시 돌린다."""
import pathlib, re, sys
from fontTools.subset import Options, Subsetter
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont
ROOT = pathlib.Path(__file__).resolve().parents[2]; RES = ROOT / 'app/src/main/res'


def cut(src, weight, chars, name, out):
    f = instantiateVariableFont(TTFont(src), {'wght': weight}); o = Options(); o.layout_features = ['tnum', 'kern', 'case', 'calt', 'ccmp', 'locl', 'mark']; o.name_IDs = ['*']; o.hinting = False
    s = Subsetter(o); s.populate(text=chars); s.subset(f)
    for r in list(f['name'].names):   # 고친 글꼴은 원래 이름을 쓰지 않는다(OFL 3항)
        if r.nameID in (1, 4, 16): r.string = name
        elif r.nameID == 6: r.string = name.replace(' ', '')
        elif r.nameID in (2, 17): r.string = 'Regular'
        elif r.nameID in (3, 21, 22, 25): f['name'].names.remove(r)
    f.save(RES / 'font' / out); print(out, (RES / 'font' / out).stat().st_size)


text = ''.join(re.sub(r'<[^>]+>', '', p.read_text(encoding='utf8')) for p in RES.glob('values*/strings.xml'))
latin = ''.join(map(chr, range(32, 127))) + '·–—…‘’“”×±°→'
cut(sys.argv[1], 180, '0123456789:+-', 'Flux Digits', 'digits_thin.ttf')
cut(sys.argv[1], 400, latin + text, 'Flux Text', 'text_regular.ttf')
cut(sys.argv[1], 600, latin + text, 'Flux Text Medium', 'text_medium.ttf')
