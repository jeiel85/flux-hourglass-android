// 좌표: 화면은 가운데가 (0,0)이고 y가 위. 유리 단위로 잰다(목에서 유리 끝까지가 1).
// 유리는 화면에서 uTurn만큼 돌아가 있고, 방(벽과 빛)은 화면에서 uRoom만큼 돌아가 있다.
uniform vec2 uRes;            // 지금 그리는 판의 크기(px)
uniform vec4 uEye;            // 유리 가운데의 자리(px 둘), 유리 단위 하나의 길이(px), 내려다보는 기울기(탄젠트)
uniform vec2 uTurn, uRoom;    // (cos, sin)
uniform vec2 uLean;           // 기기를 앞뒤·좌우로 기울인 정도. 비친 빛이 미끄러진다
uniform float uTime, uGrain;  // uGrain: 알갱이 하나의 크기(유리 단위)
uniform vec4 uDens;           // 유리 좌표를 칸 그림의 좌표로: 곱 둘, 더하기 둘
uniform sampler2D uDensity;
uniform int uKind;            // 0 모래, 1 쇠구슬, 2 밤바다, 3 불씨
uniform vec3 uHueA, uHueB, uHueC;
uniform vec4 uWall;           // 벽의 밝기(빛 닿는 곳, 먼 곳), 그림자 세기, 노출
#define PI 3.14159265
const float WIDE = .398, BELLY = .530, END = .938, NECK = .0165, GATE = .020, SKIN = .0125, PLASTER = 2.4;   // PLASTER: 구워 둔 회벽 무늬 한 장의 너비

float sq(float x) { return x * x; }
float pw(float x, float p) { return pow(max(x, 0.), p); }   // pow는 밑이 음수면 값이 정해지지 않는다
vec3 clean(vec3 c) { return c.r >= 0. && c.g >= 0. && c.b >= 0. && c.r < 64. && c.g < 64. && c.b < 64. ? c : vec3(0); }
float hash(float n) { return fract(sin(mod(n, 971.) * 12.9898) * 43758.547); }
float hash2(vec2 p) { p = fract(p * vec2(123.34, 456.21)); p += dot(p, p + 45.32); return fract(p.x * p.y); }
float noise(vec2 p) { vec2 i = floor(p), f = fract(p); f = f * f * (3. - 2. * f); return mix(mix(hash2(i), hash2(i + vec2(1, 0)), f.x), mix(hash2(i + vec2(0, 1)), hash2(i + 1.), f.x), f.y); }

vec2 turnTo(vec2 p, vec2 r) { return vec2(r.x * p.x + r.y * p.y, -r.y * p.x + r.x * p.y); }   // 화면 → 돌아간 쪽
vec2 turnBack(vec2 p, vec2 r) { return vec2(r.x * p.x - r.y * p.y, r.y * p.x + r.x * p.y); }
vec2 screenAt(vec2 frag) { return (frag - uEye.xy) / uEye.z; }
vec2 upward() { return turnBack(vec2(0, 1), uRoom); }   // 방의 위쪽이 화면에서 어디인지

// 안쪽 반지름. Glass.java의 inner()와 같은 식.
float inner(float y) {
    float t = abs(y);
    if (t >= END) return 0.;
    if (t < BELLY) return NECK + (WIDE - NECK) * pw(sin(PI / 2. * pw(t / BELLY, 1.12)), 1.42);
    return WIDE * sqrt(max(0., 1. - pw((t - BELLY) / (END - BELLY), 2.08)));
}
// 바깥 반지름. 목과 양 끝은 두껍다.
float outer(float y) {
    float t = abs(y);
    if (t >= 1.) return 0.;
    float w = SKIN + .021 * exp(-sq(t / .055));
    if (t < BELLY) return inner(y) + w;
    return (WIDE + SKIN) * sqrt(max(0., 1. - pw((t - BELLY) / (1. - BELLY), 2.16)));
}
// 바깥·안쪽 윤곽에서 몇 할 자리인지. 1이 윤곽이고 넘으면 밖이다. 둥근 끝에서도 끊기지 않는다.
float partOuter(vec2 g) { float t = abs(g.y); return t < BELLY ? abs(g.x) / outer(g.y) : sqrt(sq(g.x / (WIDE + SKIN)) + pw((t - BELLY) / (1. - BELLY), 2.16)); }
float partInner(vec2 g) { float t = abs(g.y); return t < BELLY ? abs(g.x) / inner(g.y) : sqrt(sq(g.x / WIDE) + pw((t - BELLY) / (END - BELLY), 2.08)); }
float leanOuter(float y) { return clamp((outer(y + .002) - outer(y - .002)) / .004, -30., 30.); }
float leanInner(float y) { return clamp((inner(y + .002) - inner(y - .002)) / .004, -30., 30.); }
float dens(vec2 g) { return texture(uDensity, g * uDens.xy + uDens.zw).r; }
// 모래의 겉면. 높이 그림(SandSim.tops)은 중력의 반대쪽을 위로 놓고 잰 것이다.
// 좌우의 높이를 둘레를 따라 이으면 똑바로 섰을 때는 둥근 더미가, 기울었을 때는 기운 평면이 된다.
uniform sampler2D uTops;
uniform vec2 uDown;           // 모래가 떨어지는 쪽(유리 기준)
float top1(float a, float room) { return texture(uTops, vec2(a / 1.12 + .5, room * .5 + .25)).r; }
float surface(vec2 az, float room) { float r = length(az); return mix(top1(-r, room), top1(r, room), .5 + .5 * az.x / max(r, 1e-4)); }
vec2 middle(float y) { return vec2(0, y > 0. ? BELLY : -BELLY); }
// 방 한가운데에서 잰 자리: 옆, 앞뒤, 위
vec3 toPile(vec3 p) { vec2 q = p.xy - middle(p.y), up = -uDown; return vec3(dot(q, vec2(up.y, -up.x)), p.z, dot(q, up)); }
// 겉면 아래로 얼마나 들어와 있는지. 양수면 모래 속이다.
float buried(vec3 p) { vec3 q = toPile(p); return surface(q.xy, step(0., p.y)) - q.z; }
// 겉면이 바라보는 쪽
vec3 facing(vec2 az, float room) {
    const float e = .016; float a = surface(az + vec2(e, 0), room) - surface(az - vec2(e, 0), room), b = surface(az + vec2(0, e), room) - surface(az - vec2(0, e), room); vec2 up = -uDown;
    return normalize(vec3(up * 2. * e - vec2(up.y, -up.x) * a, -b));
}

// 큰 창 하나와 맞은편의 가는 반사판. 방향은 방 기준.
vec3 keyDir() { return normalize(vec3(-.62 + uLean.x * .5, .58 + uLean.y * .4, .53)); }
float band(float x, float a, float b, float s) { return smoothstep(a - s, a + s, x) * smoothstep(b + s, b - s, x); }
float lamps(vec3 d) {
    d = normalize(d + vec3(uLean.x * .35, uLean.y * .35, 0));
    float az = atan(d.x, d.z), el = asin(clamp(d.y, -1., 1.));
    float pane = band(az, -1.32, -.66, .035) * smoothstep(-.20, .10, el) * smoothstep(1.07, .97, el);
    pane *= 1. - .82 * band(az, -1.005, -.985, .012) - .82 * band(el, .44, .455, .014);   // 창살
    float strip = band(az, .86, 1.02, .05) * band(el, -.75, .85, .16);
    return pane * 2.6 + strip * .55 + .05 * smoothstep(-.4, 1., d.y);
}
// 알갱이가 받는 빛: 방향은 유리 기준
vec3 toRoom(vec3 g) { return vec3(turnTo(turnBack(g.xy, uTurn), uRoom), g.z); }
vec3 toGlass(vec3 r) { return vec3(turnTo(turnBack(r.xy, uRoom), uTurn), r.z); }

vec3 heatHue(float h) {   // 식어 가는 불씨의 빛: 검붉은 데서 주황으로
    return h * h * vec3(1.15, .20, .022) + pw(h, 5.) * vec3(1.5, .95, .30);
}
// 쇠구슬이 비추는 방. n은 화면 기준
vec3 steel(vec3 n, float shade) {
    vec3 r = reflect(vec3(0, 0, -1), n); r = vec3(turnTo(r.xy, uRoom), r.z);
    float e = lamps(r) * 1.5 + (r.z < 0. ? mix(uWall.y, uWall.x, clamp(.5 - r.x * .6 + r.y * .3, 0., 1.)) * 1.5 : .02 + .10 * smoothstep(-.9, .2, r.y)) ;
    return uHueA * e * shade * (.30 + .70 * n.z);
}
// 알갱이 하나의 바탕색과 스스로 내는 빛
vec3 grainHue(float seed) {
    float k = hash(seed * 513.7 + 3.1);
    vec3 c = mix(uHueA, uHueB, hash(seed * 91.3));
    return k > .945 ? uHueC : k > .90 ? c * 1.35 : c;
}
vec3 grainGlow(float seed, float stir, float heat, vec2 at) {
    if (uKind == 2) { float e = sq(stir) * (.25 + 1.1 * sq(hash(seed * 77.7))); return vec3(.015, .30, .62) * e + vec3(.30, .85, 1.) * e * e * .8 + vec3(0, .0012, .004); }
    if (uKind == 3) {
        // 겉은 재로 덮이고 속이 달아 있어 얼룩덜룩하다
        float crust = smoothstep(.25, .78, noise(at * 17. + uTime * .05) * .65 + noise(at * 43. - uTime * .03) * .35), k = hash(seed * 57.), f = 1. + .10 * sin(uTime * (1.2 + 2.4 * hash(seed * 31.)) + seed * 60.);
        return heatHue(clamp(heat >= 1. ? (.20 + .52 * crust + .22 * k) * f + .25 * stir : heat * (.70 + .45 * k) * f, 0., 1.15));
    }
    return vec3(0);
}
