// 스스로 빛나는 알갱이의 번짐. 여러 자리에서 그 간격만큼 낮은 밉을 읽고, 멀수록 옅게 섞어 가장자리도 잡티도 지지 않게 한다.
// 부드러운 빛이라 화면의 4분의 1 크기로 그려 늘린다. 화면 크기로 그리면 유리보다 더 많은 품이 든다.
uniform sampler2D uSand;
out vec4 color;
void main() {
    vec2 uv = gl_FragCoord.xy / uRes; float tall = float(textureSize(uSand, 0).y);
    vec3 near = vec3(0), far = vec3(0); float a = hash2(gl_FragCoord.xy) * 1.1, wn = 0., wf = 0.;
    for (int i = 0; i < 24; i++) {
        float t = (float(i) + .5) / 24., r = .13 * t * sqrt(t), k = t * t; a += 2.39996;
        vec3 m = textureLod(uSand, uv + vec2(cos(a), sin(a)) * r / uRes * uRes.y, log2(1. + r * tall * .62)).rgb; float n = k * exp(-r / .0095), f = k * exp(-r / .036);
        near += max(vec3(0), m - .02) * n; far += max(vec3(0), m - .02) * f; wn += n; wf += f;
    }
    color = vec4(near / wn * .50 + far / wf * .42, 1);
}
