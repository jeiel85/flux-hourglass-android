"""앱의 모래 계산(SandSim.java)을 실제로 돌리고, 앱의 셰이더로 그려 한 장에 늘어놓는다. Gradle 없이 몇 초면 된다.
쓰는 법: python tools/glass/preview.py 나올파일.png [너비x높이] left:0.6,run:3,room:night room:day,kind:1,n:5000,pitch:0.0093 ...
  흐름: n left rate run tilt to ease pitch (Dump.java)   모습: room(night/day) kind(0 모래 1 쇠구슬 2 밤바다 3 불씨) turn zoom len flow gleam lx ly t q"""
import base64, json, math, os, pathlib, subprocess, sys, tempfile
ROOT = pathlib.Path(__file__).resolve().parents[2]
SHADERS, SAND = ROOT / 'app/src/main/assets/glass', ROOT / 'app/src/main/java/com/flux/hourglass/sand'
CHROME = r'C:\Program Files\Google\Chrome\Application\chrome.exe'
JAVA = pathlib.Path(r'C:\Program Files\Android\Android Studio\jbr\bin')


def value(v):
    try: return float(v)
    except ValueError: return v


def main():
    out = pathlib.Path(sys.argv[1]).resolve(); args = sys.argv[2:]; w, h = 405, 900
    if args and 'x' in args[0] and ':' not in args[0]: w, h = map(int, args.pop(0).split('x'))
    shots = [{k: value(v) for k, v in (kv.split(':') for kv in s.split(','))} for s in args]
    for s in shots:
        for k in ('kind',):
            if k in s: s[k] = int(s[k])
    cols = min(len(shots), 6); rows = math.ceil(len(shots) / cols)
    with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as t:
        t = pathlib.Path(t)
        files = [SAND / 'Glass.java', SAND / 'SandSim.java', ROOT / 'tools/glass/Dump.java']
        cls = pathlib.Path(os.environ.get('GLASS_CLASSES', t / 'cls')); cls.mkdir(parents=True, exist_ok=True); made = cls / 'Dump.class'
        if not made.exists() or made.stat().st_mtime < max(f.stat().st_mtime for f in files):
            subprocess.run([JAVA / 'javac.exe', '-J-Xmx200m', '-encoding', 'UTF-8', '-d', cls, *files], check=True)
        data = []
        for i, a in enumerate(args):
            r = subprocess.run([JAVA / 'java.exe', '-Xmx200m', '-Dstderr.encoding=UTF-8', '-cp', cls, 'Dump', t / f'{i}.bin', a], capture_output=True, text=True, encoding='utf8'); print(r.stderr.strip())
            data.append(base64.b64encode((t / f'{i}.bin').read_bytes()).decode())
        src = {p.name: p.read_text(encoding='utf8') for p in SHADERS.iterdir()}
        font = base64.b64encode((ROOT / 'app/src/main/res/font/digits_thin.ttf').read_bytes()).decode()
        html = f'<meta charset=utf8><style>@font-face{{font-family:Digits;src:url(data:font/ttf;base64,{font})}}*{{margin:0}}body{{background:#000;width:{cols*w}px;font-size:0}}pre{{color:#f66;font:14px monospace;white-space:pre-wrap}}</style><body><script>const SRC={json.dumps(src)},SHOTS={json.dumps(shots)},DATA={json.dumps(data)},W={w},H={h},COLS={cols};{(ROOT / "tools/glass/preview.js").read_text(encoding="utf8")}</script>'
        p = t / 'p.html'; p.write_text(html, encoding='utf8')
        r = subprocess.run([CHROME, '--headless=new', '--use-angle=d3d11', '--ignore-gpu-blocklist', '--force-high-performance-gpu', '--hide-scrollbars', '--no-first-run', '--disable-extensions', f'--user-data-dir={t}/u', f'--window-size={cols*w},{rows*h}', '--virtual-time-budget=20000', '--timeout=60000', f'--screenshot={out}', p.as_uri()], capture_output=True, text=True, timeout=110)
        if not out.exists(): print(r.stderr[-2000:]); sys.exit(1)


main()
