// 모래의 몸. 겉면의 높이로 만든 둥근 덩어리를 눈에서부터 더듬어 들어가 처음 닿는 곳을 찾는다.
// 그 위에 진짜 알갱이(grain.*)가 덮이므로 여기서는 알갱이 틈으로 보이는 어두운 바탕만 맡는다.
out vec4 color;

void main() {
    vec2 s = screenAt(gl_FragCoord.xy), up = upward() * uEye.w;
    vec2 flat0 = turnTo(s, uTurn);
    if (abs(flat0.y) > END + .03 || abs(flat0.x) > WIDE + .03) discard;
    // 눈길이 유리 안에 들어가고 나오는 곳을 먼저 찾아 그 사이만 더듬는다. 가장자리의 얇은 모래를 건너뛰지 않게.
    float into = 0., away = 0.;
    for (int i = 0; i < 3; i++) {
        vec2 a = turnTo(s + up * into, uTurn), b = turnTo(s + up * away, uTurn); float ra = inner(a.y), rb = inner(b.y);
        into = sqrt(max(0., ra * ra - a.x * a.x)); away = -sqrt(max(0., rb * rb - b.x * b.x));
    }
    float back = away + .0005; into += .010; away -= .010;
    float z = into, stride = (into - away) / 22., hit = -9., last = z;
    for (int i = 0; i < 23; i++) {
        vec3 p = vec3(turnTo(s + up * z, uTurn), z);
        if (length(p.xz) < inner(p.y) + .002 && buried(p) > 0.) { hit = z; break; }
        last = z; z -= stride;
    }
    // 바닥에 얇게 깔린 모래는 걸음 사이로 빠진다. 뒤쪽 유리에 닿는 자리가 모래 속이면 그 앞에 겉면이 있다.
    if (hit < -8.) { vec3 p = vec3(turnTo(s + up * back, uTurn), back); if (abs(length(p.xz) - inner(p.y)) < .002 && buried(p) > 0.) { hit = back; last = min(back + stride, into); } }
    if (hit < -8.) discard;
    for (int i = 0; i < 5; i++) { float m = (hit + last) * .5; vec3 p = vec3(turnTo(s + up * m, uTurn), m); if (length(p.xz) < inner(p.y) + .002 && buried(p) > 0.) hit = m; else last = m; }
    vec3 p = vec3(turnTo(s + up * hit, uTurn), hit);
    float r = length(p.xz), wall = inner(p.y);
    // 유리에 눌린 옆면인지 드러난 윗면인지. 윗면의 테두리를 옆면으로 여기면 알갱이 결이 가로로 늘어진다.
    bool side = r > wall - uGrain * 2.2 && buried(p) > uGrain * .7;
    vec3 n; float face = .66;
    if (side) n = normalize(vec3(p.x, -(inner(p.y + .004) - inner(p.y - .004)) / .008 * r, p.z));
    else { vec3 k = toPile(p); n = facing(k.xy, step(0., p.y)); face = 1.; }
    // 알갱이 결: 겉면을 편 평면에 알갱이를 흩어 놓고 가장 가까운 것을 고른다
    vec2 q = (side ? vec2(atan(p.x, p.z) * max(wall, .02), p.y) : abs(n.z) > max(abs(n.x), abs(n.y)) ? p.xy : abs(n.x) > abs(n.y) ? p.zy : p.xz) / uGrain * 1.22, cell = floor(q), id = cell, near = vec2(0); float d = 9.;
    for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) { vec2 k = cell + vec2(i, j), o = k + .5 + (vec2(hash2(k + 3.1), hash2(k + 17.7)) - .5) * .85 - q; float e = dot(o, o) * (1. + .5 * hash2(k + 9.)); if (e < d) { d = e; id = k; near = -o; } }
    float seed = hash2(id + 41.3), dome = sqrt(max(0., 1. - d * 2.1)); vec3 l = toGlass(keyDir());
    vec3 f = vec3(hash(seed * 11.3) - .5, hash(seed * 23.9) - .5, hash(seed * 47.1) - .5) * 2., m = normalize(n + f * .55);
    float lit = max(0., dot(m, l)), wrap = max(0., dot(n, l) * .72 + .28), glint = pow(max(0., dot(normalize(n * .35 + f), normalize(l + vec3(0, 0, 1)))), 90.) * 4. * step(.35, hash(seed * 3.77));
    vec3 base = grainHue(seed) * face * (.085 + .62 * wrap + .95 * lit * wrap) * (.56 + .40 * dome + .34 * dot(near, l.xy)) + vec3(1., .97, .92) * glint * wrap * dome * (uKind == 0 ? .8 : .2);
    if (uKind == 1) {
        // 쇠구슬은 벌집처럼 박힌 공으로 그린다. 앞에 세운 진짜 구슬과 크기와 밝기가 같다.
        vec2 b = q / 1.22 * 1.12, t2 = vec2(9);
        for (int j = -1; j <= 1; j++) { float row = floor(b.y / .866 + .5) + float(j), x = mod(row, 2.) * .5, c = floor(b.x - x + .5) + x; vec2 o = b - vec2(c, row * .866) - (vec2(hash2(vec2(c, row)), hash2(vec2(row, c) + 5.)) - .5) * .22; if (dot(o, o) < dot(t2, t2)) t2 = o; }
        t2 /= .60; float h = sqrt(max(0., 1. - dot(t2, t2))); vec3 a = normalize(cross(vec3(0, 1, .01), n)), e = cross(n, a), ng = normalize((face > .9 ? vec3(1, 0, 0) * t2.x + vec3(0, 0, 1) * t2.y : a * t2.x + e * t2.y) + n * (h + .02));
        base = steel(vec3(turnBack(ng.xy, uTurn), ng.z), h > 0. ? .25 + .75 * face : .06);
    }
    color = vec4(clean(base + grainGlow(seed, 0., p.y * turnTo(upward(), uTurn).y > 0. ? 1. : .03, side ? p.xy : p.xz) * (.35 + .5 * dome)), 1);
    // 진짜 알갱이가 바탕에 묻히지 않게 한 알만큼 뒤로 물린다. 비스듬히 보이는 윗면은 알갱이 하나가 앞뒤로 길게 걸치므로 그만큼 더 물린다.
    float slant = side ? 1. : clamp(dot(n, normalize(vec3(turnTo(up, uTurn), 1))), .12, 1.);
    gl_FragDepth = .5 - hit * .9 + .001 + uGrain * (.8 + .5 * sqrt(1. - slant * slant) / slant);
}
