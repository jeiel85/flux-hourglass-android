// 벽, 그림자, 유리, 그 안의 모래를 한 장으로 모은다.
uniform sampler2D uSand;     // 모래 판(밉맵 있음)
uniform float uGleam;        // 끝났을 때 유리를 훑고 지나가는 빛의 자리(-1이면 없음)
uniform float uBloom;
out vec4 color;
const float FAR = .46, N = 1.5;

vec2 sandUv(vec2 glass) { return (uEye.xy + turnBack(glass, uTurn) * uEye.z) / uRes; }

// 유리를 지난 빛이 벽에 남기는 자국
float shadowOf(vec2 g) {
    float u = partOuter(g), o = outer(min(abs(g.y), .97)), edge = abs(g.y) > 1.1 ? 0. : smoothstep(1. + .034 / max(o, .05), 1. - .022 / max(o, .05), u);
    if (edge < .001) return 1.;
    float ui = partInner(g), solid = smoothstep(1., 1.5, ui), e = uGrain * 4.;
    float glass = mix(.36, .82, smoothstep(1.02, .86, u)) + .60 * exp(-sq((u - .80) / .055)) * smoothstep(1.06, .98, ui);
    float sand = (dens(g) * 2. + dens(g + vec2(e, 0)) + dens(g - vec2(e, 0)) + dens(g + vec2(0, e)) + dens(g - vec2(0, e)) + dens(g + vec2(e, e)) + dens(g - vec2(e, e)) + dens(g + vec2(e, -e)) + dens(g - vec2(e, -e))) / 10.;
    sand = max(sand, smoothstep(.060, .020, abs(g.y)) * smoothstep(2.4, .6, ui) * .9);
    return mix(1., glass * (1. - .86 * sand), edge);
}

vec3 wall(vec2 s) {
    vec2 r = turnTo(s, uRoom);
    float pool = exp(-dot((r - vec2(-.20, .34)) * vec2(1.05, .74), (r - vec2(-.20, .34)) * vec2(1.05, .74)) * 1.25);
    // 회벽의 잔결. 옆빛이라 결이 드러난다.
    float a = noise(r * 21.) + .5 * noise(r * 47. + 3.) + .25 * noise(r * 131.), b = noise((r + vec2(-.006, .005)) * 21.) + .5 * noise((r + vec2(-.006, .005)) * 47. + 3.) + .25 * noise((r + vec2(-.0024, .002)) * 131.);
    float plaster = 1. + (a - b) * .30 + (noise(r * 3.1) - .5) * .09;
    vec3 k = keyDir(); vec2 off = k.xy / k.z * FAR;
    vec2 from = turnTo(turnBack(r + off * vec2(.62, .42), uRoom), uTurn);
    float shade = mix(1., shadowOf(from), uWall.z);
    return vec3(mix(uWall.y, uWall.x, pool)) * plaster * shade * vec3(1., .992, .978);
}

// 유리를 지나 꺾인 눈길이 만나는 것. turn은 옆으로 꺾인 각.
vec3 beyond(vec2 s, vec2 side, float turn) {
    float c = cos(turn);
    vec3 d = vec3(side * sin(turn), -c);
    vec3 far = c > .12 ? wall(s + clamp(d.xy / max(c, .12) * FAR, -2., 2.)) : vec3(0);
    vec3 rd = vec3(turnTo(d.xy, uRoom), d.z);
    return mix(vec3(lamps(rd) * .9 + uWall.y * .25), far, smoothstep(.12, .42, c));
}
float fresnel(float c) { return .04 + .96 * pw(1. - c, 5.); }

// 스스로 빛나는 알갱이의 번짐. 여러 자리에서 그 간격만큼 낮은 밉을 읽고, 멀수록 옅게 섞어 가장자리도 잡티도 지지 않게 한다.
vec3 spread(vec2 uv) {
    vec3 near = vec3(0), far = vec3(0); float a = hash2(gl_FragCoord.xy) * 1.1, wn = 0., wf = 0.;
    for (int i = 0; i < 24; i++) {
        float t = (float(i) + .5) / 24., r = .13 * t * sqrt(t), k = t * t; a += 2.39996;
        vec3 m = textureLod(uSand, uv + vec2(cos(a), sin(a)) * r / uRes * uRes.y, log2(1. + r * uRes.y * .62)).rgb; float n = k * exp(-r / .0095), f = k * exp(-r / .036);
        near += max(vec3(0), m - .02) * n; far += max(vec3(0), m - .02) * f; wn += n; wf += f;
    }
    return near / wn * .50 + far / wf * .42;
}

void main() {
    vec2 s = screenAt(gl_FragCoord.xy), g = turnTo(s, uTurn);
    vec3 back = wall(s), c = back;
    float uo = partOuter(g), w = max(fwidth(uo), 1e-4), cover = abs(g.y) < 1.01 ? smoothstep(1. + w, 1. - w, uo) : 0.;
    if (cover > 0.) {
        // 면의 진짜 방향에서 들어가고 나가는 각을 구한다. 얇은 데서는 서로 지워지고 가장자리와 두꺼운 데서만 크게 꺾인다.
        float sg = g.x < 0. ? -1. : 1., o = max(outer(g.y), 1e-4), ir = inner(g.y), so = leanOuter(g.y), u = clamp(abs(g.x) / o, 0., .9999), ui = partInner(g);
        vec3 nf = normalize(vec3(u * sg, -so, sqrt(1. - u * u)));
        float al = acos(clamp(nf.z, 0., 1.)), be = asin(sin(al) / N), f = fresnel(nf.z), turn; bool meets = ui < N, inside = ui < 1.;
        vec2 away = length(nf.xy) > 1e-4 ? normalize(nf.xy) : vec2(0); vec3 ni = nf; float ga = asin(min(1., ui / N)), thick;
        if (inside) { float v = clamp(abs(g.x) / max(ir, 1e-4), 0., .9999); ni = normalize(vec3(v * sg, -leanInner(g.y), sqrt(1. - v * v))); float ep = acos(clamp(ni.z, 0., 1.)); turn = 2. * ((al - be) - (ep - asin(sin(ep) / N))); thick = .15; }
        else if (meets) { turn = 2. * (al - be) - (PI - 2. * ga); thick = .6; }
        else { turn = 2. * (al - be); thick = 1.; }
        vec2 side = turnBack(-away, uTurn);
        vec3 through = beyond(s, side, turn) * mix(1., .78, thick) * (1. - f) * .95;
        // 오목한 뒤쪽 면에 맺힌 창
        vec3 nb = normalize(vec3(-ni.xy, ni.z + .12)); float backLamp = inside ? lamps(toRoom(reflect(vec3(0, 0, -1), nb))) * .045 : 0.;
        vec3 body = through + backLamp;
        if (meets) {
            // 유리가 안의 것을 가장자리까지 부풀려 보인다
            float ua = clamp(uo, 0., .9999), k = sin(min(PI / 2., ga + asin(ua) - asin(ua / N))) / max(ui, 1e-3), t = abs(g.y);
            vec2 at = t < BELLY ? vec2(g.x * k, g.y) : vec2(g.x * k, sign(g.y) * (BELLY + (t - BELLY) * k));
            vec4 m = texture(uSand, sandUv(at)); body = mix(body, m.rgb / max(m.a, .001), clamp(m.a, 0., 1.) * smoothstep(1., .985, uo)) * mix(1., .55, smoothstep(.93, 1., uo));
        }
        // 앞쪽 바깥 면과 안쪽 면에 비친 창
        float front = lamps(toRoom(reflect(vec3(0, 0, -1), nf))) * (f * 1.2 + .030);
        if (inside) front += lamps(toRoom(reflect(vec3(0, 0, -1), ni))) * (.018 + .22 * pw(1. - ni.z, 4.));
        body += front * vec3(1., .995, .985);
        if (uGleam > -.99) { float e = g.y * .8 + g.x * .6 - uGleam; body += vec3(1.) * exp(-sq(e / .05)) * (.22 + 1.6 * pw(u, 6.)); }
        c = mix(back, body, cover);
    }
    // 스스로 빛나는 알갱이의 번짐
    if (uBloom > 0.) c += spread(gl_FragCoord.xy / uRes) * uBloom;
    c = clean(c) * uWall.w;
    vec2 v = gl_FragCoord.xy / uRes - .5; c *= 1. - .55 * dot(v, v);
    c = (c * (2.51 * c + .03)) / (c * (2.43 * c + .59) + .14);   // 필름처럼 눌러 담기
    c = pow(clamp(c, 0., 1.), vec3(1. / 2.2));
    c += (hash2(gl_FragCoord.xy + fract(uTime) * 61.) - .5) * .016;
    color = vec4(c, 1);
}
