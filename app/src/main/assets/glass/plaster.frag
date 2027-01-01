// 회벽의 잔결. 옆빛이라 결이 드러난다. 늘 같은 무늬라서 처음에 한 번만 구워 두고, 벽을 그릴 때는 읽기만 한다.
out vec4 color;
void main() {
    vec2 r = (gl_FragCoord.xy / uRes - .5) * PLASTER;
    float a = noise(r * 21.) + .5 * noise(r * 47. + 3.) + .25 * noise(r * 131.), b = noise((r + vec2(-.006, .005)) * 21.) + .5 * noise((r + vec2(-.006, .005)) * 47. + 3.) + .25 * noise((r + vec2(-.0024, .002)) * 131.);
    color = vec4((1. + (a - b) * .30 + (noise(r * 3.1) - .5) * .09) * .5, 0, 0, 1);
}
