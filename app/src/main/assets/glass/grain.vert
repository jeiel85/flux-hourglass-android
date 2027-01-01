// 알갱이 하나를 점 하나로 세운다.
// uPart 0: 유리 앞면에 닿은 알갱이와 나는 알갱이. 1: 겉면의 알갱이를 둘레로 옮겨 심은 것. 2: 목에서 떨어지는 가는 줄기.
layout(location = 0) in vec4 aBody;    // 자리, 빠르기
layout(location = 1) in vec4 aKind;    // 씨앗, 움직인 정도, 식은 정도, 깊이
uniform int uPart;
uniform vec4 uStream;                  // 떨어지는 쪽(유리 기준, 둘), 안 씀, 굵기
flat out vec3 vHue, vGlow, vFace;
flat out vec4 vShape;                  // 늘어난 방향(화면), 늘어난 비율, 반짝임

void place(vec3 g, float size) {
    vec2 s = turnBack(g.xy, uTurn) - upward() * uEye.w * g.z;
    vec2 px = uEye.xy + s * uEye.z;
    gl_Position = vec4(px / uRes * 2. - 1., (.5 - g.z * .9) * 2. - 1., 1);
    gl_PointSize = max(1.5, size * uEye.z);
}

void main() {
    vec4 body = aBody, kind = aKind; vec3 g, n; float size = uGrain * (.92 + .42 * hash(kind.x * 219.3));
    vec3 l = toGlass(keyDir()); vec2 run = vec2(0); float seed = kind.x, shade = 1.;
    vShape = vec4(1, 0, 1, 0);
    if (uPart == 2) {
        // 굵기를 채우는 잔알갱이. 모래의 양에는 들지 않는다.
        float i = float(gl_VertexID); seed = hash(i * 1.37 + .5); bool throat = gl_VertexID % 5 == 0; float life = fract(hash(i * .713) + uTime * (.9 + .5 * hash(i * 2.9)));
        float t = life * (throat ? .10 : .75), d = (.50 + 2.5 * t) * t;
        if (hash(i * 5.1) > uStream.w) { gl_Position = vec4(9); gl_PointSize = 1.; return; }
        vec2 side = vec2(-uStream.y, uStream.x); float a = hash(i * 3.3) * 2. * PI, rr = sqrt(hash(i * 7.7)) * NECK * mix(.92, .26 + .42 * uStream.w, smoothstep(0., .05, d)) * (1. + d * .3);
        g = vec3(vec2(0, sign(uStream.y)) * (.50 * t - GATE * 1.5) + uStream.xy * 2.5 * t * t + side * cos(a) * rr, sin(a) * rr);
        if (t > .08 && (dens(g.xy) > .45 || abs(g.x) > inner(g.y))) { gl_Position = vec4(9); gl_PointSize = 1.; return; }
        run = uStream.xy * 5. * t + vec2(0, sign(uStream.y)) * .50; n = normalize(vec3(side * cos(a), sin(a) + .6)); size *= .56; kind = vec4(seed, 1., .999, 2.);
    } else if (uPart == 1) {
        // 겉면에서의 깊이는 그대로 두고, 같은 거리의 둘레 어딘가로 옮겨 그곳의 높이에 맞춘다.
        float room = step(0., body.y); vec3 k = toPile(vec3(body.xy, 0)); float below = top1(k.x, room) - k.z, a = (hash(seed * 71.7 + float(gl_InstanceID) * 1.618) - .5) * PI;
        // 옮겨 심은 것끼리 거리가 같으면 동심원 띠가 보인다. 멀고 가까운 쪽으로도 몇 알씩 흩는다.
        seed = hash(seed * 33.1 + float(gl_InstanceID) * 3.7); float far = k.x + sign(k.x) * (hash(seed * 7.) - .5) * uGrain * 9.;
        vec2 az, up = -uDown;
        for (int i = 0; i < 2; i++) {
            az = vec2(far * cos(a), abs(far) * sin(a)); g = vec3(middle(body.y) + vec2(up.y, -up.x) * az.x + up * (surface(az, room) - below), az.y);
            // 흩다가 유리 밖으로 나간 것은 안으로 접어 넣는다. 버리면 테두리에만 알갱이가 모자란다.
            float over = length(g.xz) - inner(g.y) + uGrain * .4; if (over > 0.) far -= sign(far) * min(over * 2., uGrain * 10.); else break;
        }
        n = facing(az, room); shade = 1. - .62 * kind.w;
        float edge = length(g.xz) - inner(g.y);
        // 앞 유리에 눌린 속 알갱이는 옆면의 것(uPart 0)이 맡는다. 윗면의 빛을 받은 채로 비쳐 보이면 안 된다.
        if (edge > -uGrain * .3 || g.y * body.y < 0. || (g.z > 0. && edge > -uGrain * 3. && below > uGrain * .7)) { gl_Position = vec4(9); gl_PointSize = 1.; return; }
    } else {
        float wall = inner(body.y), z = sqrt(max(0., wall * wall - body.x * body.x));
        if (kind.w > 1.5) {
            float k = hash(seed * 17.9) * 2. - 1.; g = vec3(body.xy, abs(body.x) < NECK * 1.6 ? k * NECK * .7 : k * z * .9); run = body.zw; n = normalize(vec3(k * .5, .3, .8));
        } else {
            // 앞 유리까지 모래가 찬 높이에서만 앞면에 붙인다. 솟은 더미의 몸통은 겉면 쪽이 맡는다.
            if (buried(vec3(body.xy, z)) < 0.) { gl_Position = vec4(9); gl_PointSize = 1.; return; }
            g = vec3(body.xy, z - uGrain * .4 * hash(seed * 5.)); n = normalize(vec3(body.x, -(inner(body.y + .004) - inner(body.y - .004)) / .008 * wall, z + .02)); run = body.zw * .5;
        }
    }
    float speed = length(run); vec2 rs = speed > .01 ? turnBack(run / speed, uTurn) : vec2(1, 0);
    float stretch = 1. + min(6., speed * .0100 / uGrain); if (kind.w > 1.5) size *= abs(body.x) < NECK * 2. ? .62 : .84; vShape = vec4(rs, stretch, 0.);
    // 알갱이마다 제멋대로인 면
    vec3 f = vec3(hash(seed * 11.3) - .5, hash(seed * 23.9) - .5, hash(seed * 47.1) - .5) * 2.;
    vec3 m = normalize(n + f * .55); float lit = max(0., dot(m, l)), wrap = max(0., dot(n, l) * .72 + .28);
    // 움푹한 곳은 어둡다
    if (uPart == 1) shade *= 1. - .45 * smoothstep(-.9, .5, buried(g + n * uGrain * 9.) / (uGrain * 9.)); else if (uPart == 0 && kind.w < 1.5) shade *= .66;
    vec3 h = normalize(l + vec3(0, 0, 1)); float glint = pow(max(0., dot(normalize(n * .35 + f), h)), 90.) * 5. * step(.35, hash(seed * 3.77));
    vec3 hue = grainHue(seed); if (uPart != 1 && kind.w > 1.5 && uKind != 1) hue = mix(hue, uHueA * 1.05, .7);
    vHue = hue * (.085 + .62 * wrap + .95 * lit * wrap) * shade + vec3(1., .97, .92) * glint * wrap * shade * (uKind == 0 ? .8 : .25);
    vGlow = grainGlow(seed, kind.y, kind.z, uPart == 1 ? g.xz : g.xy) * mix(1., .6, float(uPart == 1) * kind.w); vFace = m; vShape.w = shade;
    place(g, size * (uPart == 1 ? 1.12 : 1.) * stretch);
}
