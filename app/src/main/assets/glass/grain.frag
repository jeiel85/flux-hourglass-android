flat in vec3 vHue, vGlow, vFace;
flat in vec4 vShape;
out vec4 color;

void main() {
    vec2 p = gl_PointCoord * 2. - 1.; p.y = -p.y;
    vec2 q = vec2(dot(p, vShape.xy), dot(p, vec2(-vShape.y, vShape.x)) * vShape.z);
    float d = dot(q, q); if (d > 1.) discard;
    float z = sqrt(1. - d);
    if (uKind == 1) {
        color = vec4(clean(steel(vec3(p.x, p.y, z), .25 + .75 * vShape.w)), 1); return;
    }
    vec2 l = turnBack(toGlass(keyDir()).xy, uTurn);
    float round1 = .74 + .34 * dot(p, l) + .18 * z;
    color = vec4(clean(vHue * round1 + vGlow * (.55 + .6 * z)), 1);
}
