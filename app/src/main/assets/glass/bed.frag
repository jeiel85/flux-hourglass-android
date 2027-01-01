// 모래의 몸. 칸 그림을 축 둘레로 돌린 둥근 덩어리를 눈에서부터 더듬어 들어가 처음 닿는 곳을 찾는다.
// 그 위에 진짜 알갱이(grain.*)가 덮이므로 여기서는 알갱이 틈으로 보이는 어두운 바탕만 맡는다.
out vec4 color;

void main() {
    vec2 s = screenAt(gl_FragCoord.xy), up = upward() * uEye.w;
    vec2 flat0 = turnTo(s, uTurn);
    if (abs(flat0.y) > END + .03 || abs(flat0.x) > WIDE + .03) discard;
    float z = WIDE + .01, stride = (2. * WIDE + .02) / 22., hit = -9., last = z;
    for (int i = 0; i < 23; i++) {
        vec3 p = vec3(turnTo(s + up * z, uTurn), z);
        if (length(p.xz) < inner(p.y) + .002 && dens3(p) > .5) { hit = z; break; }
        last = z; z -= stride;
    }
    if (hit < -8.) discard;
    for (int i = 0; i < 5; i++) { float m = (hit + last) * .5; vec3 p = vec3(turnTo(s + up * m, uTurn), m); if (length(p.xz) < inner(p.y) + .002 && dens3(p) > .5) hit = m; else last = m; }
    vec3 p = vec3(turnTo(s + up * hit, uTurn), hit);
    float r = length(p.xz), wall = inner(p.y);
    vec3 n; float face = .66;
    if (r > wall - uGrain * 2.2) n = normalize(vec3(p.x, -(inner(p.y + .004) - inner(p.y - .004)) / .008 * r, p.z));
    else { float e = uGrain * 2.5; n = -vec3(dens3(p + vec3(e, 0, 0)) - dens3(p - vec3(e, 0, 0)), dens3(p + vec3(0, e, 0)) - dens3(p - vec3(0, e, 0)), dens3(p + vec3(0, 0, e)) - dens3(p - vec3(0, 0, e))); n = length(n) > .001 ? normalize(n) : vec3(0, 1, 0); face = 1.; }
    // 알갱이 결: 겉면을 편 평면에 알갱이를 흩어 놓고 가장 가까운 것을 고른다
    vec2 q = (r > wall - uGrain * 2.2 ? vec2(atan(p.x, p.z) * max(wall, .02), p.y) : vec2(p.x, p.z)) / uGrain * 1.22, cell = floor(q), id = cell, near = vec2(0); float d = 9.;
    for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) { vec2 k = cell + vec2(i, j), o = k + .5 + (vec2(hash2(k + 3.1), hash2(k + 17.7)) - .5) * .85 - q; float e = dot(o, o) * (1. + .5 * hash2(k + 9.)); if (e < d) { d = e; id = k; near = -o; } }
    float seed = hash2(id + 41.3), dome = sqrt(max(0., 1. - d * 2.1)); vec3 l = toGlass(keyDir());
    vec3 f = vec3(hash(seed * 11.3) - .5, hash(seed * 23.9) - .5, hash(seed * 47.1) - .5) * 2., m = normalize(n + f * .55);
    float lit = max(0., dot(m, l)), wrap = max(0., dot(n, l) * .72 + .28), glint = pow(max(0., dot(normalize(n * .35 + f), normalize(l + vec3(0, 0, 1)))), 90.) * 4. * step(.35, hash(seed * 3.77));
    vec3 base = grainHue(seed) * face * (.085 + .62 * wrap + .95 * lit * wrap) * (.56 + .40 * dome + .34 * dot(near, l.xy)) + vec3(1., .97, .92) * glint * wrap * dome * (uKind == 0 ? .8 : .2);
    if (uKind == 1) { vec2 t2 = near * 1.25; float h = sqrt(max(0., 1. - dot(t2, t2))); vec3 a = normalize(cross(vec3(0, 1, .01), n)), b = cross(n, a), ng = normalize((face > .9 ? vec3(1, 0, 0) * t2.x + vec3(0, 0, 1) * t2.y : a * t2.x + b * t2.y) + n * (h + .05)); base = steel(vec3(turnBack(ng.xy, uTurn), ng.z), (h > 0. ? .55 : .1) + .35 * face); }
    color = vec4(clean(base + grainGlow(seed, 0., p.y * turnTo(upward(), uTurn).y > 0. ? 1. : .03, r > wall - uGrain * 2.2 ? p.xy : p.xz) * (.35 + .5 * dome)), 1);
    gl_FragDepth = .5 - hit * .9 + .004;
}
