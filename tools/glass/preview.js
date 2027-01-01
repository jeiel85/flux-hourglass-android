// 앱의 GlassRenderer.kt와 같은 셰이더를 같은 순서로 그린다. 한쪽을 고치면 다른 쪽도 고친다.
const say = t => { const p = document.createElement('pre'); p.textContent = t; document.body.append(p); };
const bytes = b64 => Uint8Array.from(atob(b64), c => c.charCodeAt(0));
const LOOKS = {
  0: { a: [0.86, 0.66, 0.42], b: [0.70, 0.47, 0.26], c: [0.98, 0.93, 0.84] },
  1: { a: [0.86, 0.87, 0.90], b: [0.80, 0.81, 0.85], c: [0.9, 0.9, 0.92] },
  2: { a: [0.034, 0.040, 0.052], b: [0.018, 0.022, 0.032], c: [0.10, 0.12, 0.15] },
  3: { a: [0.13, 0.122, 0.118], b: [0.060, 0.056, 0.055], c: [0.30, 0.29, 0.28] },
};
const ROOMS = { night: [0.115, 0.016, 0.80, 1.25], day: [0.80, 0.42, 0.62, 0.92] };

function shot(data, o) {
  const cv = document.createElement('canvas'); cv.width = W; cv.height = H; document.body.append(cv);
  const gl = cv.getContext('webgl2', { antialias: false, preserveDrawingBuffer: true }); if (!gl) return say('WebGL2 없음');
  const deep = gl.getExtension('EXT_color_buffer_float') || gl.getExtension('EXT_color_buffer_half_float'); gl.getExtension('OES_texture_float_linear');
  const head = '#version 300 es\nprecision highp float;precision highp int;precision highp sampler2D;\n' + SRC['common.glsl'];
  const program = (v, f) => {
    const p = gl.createProgram();
    for (const [t, n] of [[gl.VERTEX_SHADER, v], [gl.FRAGMENT_SHADER, f]]) { const s = gl.createShader(t); gl.shaderSource(s, head + SRC[n]); gl.compileShader(s); if (!gl.getShaderParameter(s, gl.COMPILE_STATUS)) say(n + ': ' + gl.getShaderInfoLog(s)); gl.attachShader(p, s); }
    gl.linkProgram(p); if (!gl.getProgramParameter(p, gl.LINK_STATUS)) say(v + '+' + f + ': ' + gl.getProgramInfoLog(p)); return p;
  };
  const bed = program('quad.vert', 'bed.frag'), grain = program('grain.vert', 'grain.frag'), stage = program('quad.vert', 'stage.frag'), bloom = program('quad.vert', 'glow.frag');
  const raw = bytes(data), dv = new DataView(raw.buffer), n = dv.getInt32(0, true), m = dv.getInt32(4, true), dw = dv.getInt32(8, true), dh = dv.getInt32(12, true), pitch = dv.getFloat32(16, true), fall = dv.getFloat32(20, true), at0 = 24 + 1024;
  const buf = (at, len) => { const b = gl.createBuffer(), va = gl.createVertexArray(); gl.bindVertexArray(va); gl.bindBuffer(gl.ARRAY_BUFFER, b); gl.bufferData(gl.ARRAY_BUFFER, raw.subarray(at, at + len * 32), gl.STATIC_DRAW); gl.enableVertexAttribArray(0); gl.vertexAttribPointer(0, 4, gl.FLOAT, false, 32, 0); gl.enableVertexAttribArray(1); gl.vertexAttribPointer(1, 4, gl.FLOAT, false, 32, 16); return va; };
  const all = buf(at0, n), skin = buf(at0 + n * 32, m), none = gl.createVertexArray();
  const dens = gl.createTexture(); gl.activeTexture(gl.TEXTURE1); gl.bindTexture(gl.TEXTURE_2D, dens); gl.pixelStorei(gl.UNPACK_ALIGNMENT, 1);
  gl.texImage2D(gl.TEXTURE_2D, 0, gl.R8, dw, dh, 0, gl.RED, gl.UNSIGNED_BYTE, raw.subarray(at0 + (n + m) * 32)); for (const k of [gl.TEXTURE_MIN_FILTER, gl.TEXTURE_MAG_FILTER]) gl.texParameteri(gl.TEXTURE_2D, k, gl.LINEAR); for (const k of [gl.TEXTURE_WRAP_S, gl.TEXTURE_WRAP_T]) gl.texParameteri(gl.TEXTURE_2D, k, gl.CLAMP_TO_EDGE);
  const tops = gl.createTexture(); gl.activeTexture(gl.TEXTURE2); gl.bindTexture(gl.TEXTURE_2D, tops); gl.texImage2D(gl.TEXTURE_2D, 0, gl.R16F, 128, 2, 0, gl.RED, gl.FLOAT, new Float32Array(raw.slice(24, at0).buffer));
  for (const k of [gl.TEXTURE_MIN_FILTER, gl.TEXTURE_MAG_FILTER]) gl.texParameteri(gl.TEXTURE_2D, k, gl.LINEAR); for (const k of [gl.TEXTURE_WRAP_S, gl.TEXTURE_WRAP_T]) gl.texParameteri(gl.TEXTURE_2D, k, gl.CLAMP_TO_EDGE);
  const plaster = gl.createTexture(), oven = gl.createFramebuffer(), baker = program('quad.vert', 'plaster.frag'); gl.activeTexture(gl.TEXTURE3); gl.bindTexture(gl.TEXTURE_2D, plaster); gl.texStorage2D(gl.TEXTURE_2D, 12, gl.R8, 2048, 2048);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR_MIPMAP_NEAREST); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR); for (const k of [gl.TEXTURE_WRAP_S, gl.TEXTURE_WRAP_T]) gl.texParameteri(gl.TEXTURE_2D, k, gl.MIRRORED_REPEAT);
  gl.bindFramebuffer(gl.FRAMEBUFFER, oven); gl.framebufferTexture2D(gl.FRAMEBUFFER, gl.COLOR_ATTACHMENT0, gl.TEXTURE_2D, plaster, 0); gl.viewport(0, 0, 2048, 2048); gl.bindVertexArray(none); gl.useProgram(baker); gl.uniform2f(gl.getUniformLocation(baker, 'uRes'), 2048, 2048); gl.drawArrays(gl.TRIANGLES, 0, 3); gl.generateMipmap(gl.TEXTURE_2D);
  const q = o.q || 1, sw = Math.round(W * q), sh = Math.round(H * q);
  const sand = gl.createTexture(); gl.activeTexture(gl.TEXTURE0); gl.bindTexture(gl.TEXTURE_2D, sand); gl.texStorage2D(gl.TEXTURE_2D, 1 + Math.floor(Math.log2(Math.max(sw, sh))), deep ? gl.RGBA16F : gl.RGBA8, sw, sh);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR_MIPMAP_LINEAR); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR); for (const k of [gl.TEXTURE_WRAP_S, gl.TEXTURE_WRAP_T]) gl.texParameteri(gl.TEXTURE_2D, k, gl.CLAMP_TO_EDGE);
  const fbo = gl.createFramebuffer(), rb = gl.createRenderbuffer(); gl.bindFramebuffer(gl.FRAMEBUFFER, fbo); gl.framebufferTexture2D(gl.FRAMEBUFFER, gl.COLOR_ATTACHMENT0, gl.TEXTURE_2D, sand, 0); gl.bindRenderbuffer(gl.RENDERBUFFER, rb); gl.renderbufferStorage(gl.RENDERBUFFER, gl.DEPTH_COMPONENT24, sw, sh); gl.framebufferRenderbuffer(gl.FRAMEBUFFER, gl.DEPTH_ATTACHMENT, gl.RENDERBUFFER, rb);
  const room = ROOMS[o.room || 'night'], look = LOOKS[o.kind || 0], rad = Math.PI / 180, tilt = (o.to ?? o.tilt ?? 0) * rad, turn = (o.turn || 0) * rad;
  const unit = Math.min(H / 2 / 1.03, W / 2 / 0.455) * (o.zoom || 1);
  const use = (p, w, h, k) => {
    gl.useProgram(p); const u = x => gl.getUniformLocation(p, x);
    gl.uniform2f(u('uRes'), w, h); gl.uniform4f(u('uEye'), w / 2, h / 2, unit * k, o.pitch ?? 0.17);
    gl.uniform2f(u('uTurn'), Math.cos(turn), Math.sin(turn)); gl.uniform2f(u('uRoom'), Math.cos(tilt + turn), Math.sin(tilt + turn)); gl.uniform2f(u('uLean'), o.lx || 0, o.ly || 0);
    gl.uniform1f(u('uTime'), o.t || 3.3); gl.uniform1f(u('uGrain'), pitch * 1.12); gl.uniform4f(u('uDens'), 1 / (pitch * dw), 1 / (pitch * 0.8660254 * dh), 0.5 + 0.25 / dw, 0.5); gl.uniform1i(u('uDensity'), 1); gl.uniform1i(u('uTops'), 2); gl.uniform2f(u('uDown'), Math.sin(fall), -Math.cos(fall)); gl.uniform1i(u('uKind'), o.kind || 0);
    gl.uniform3fv(u('uHueA'), look.a); gl.uniform3fv(u('uHueB'), look.b); gl.uniform3fv(u('uHueC'), look.c); gl.uniform4fv(u('uWall'), room); return u;
  };
  gl.viewport(0, 0, sw, sh); gl.clearColor(0, 0, 0, 0); gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT); gl.enable(gl.DEPTH_TEST); gl.disable(gl.BLEND);
  gl.bindVertexArray(none); use(bed, sw, sh, q); gl.drawArrays(gl.TRIANGLES, 0, 3);
  let u = use(grain, sw, sh, q); gl.uniform4f(u('uStream'), Math.sin(tilt), -Math.cos(tilt), o.len ?? 0.6, o.flow ?? 0.5); const copies = Math.round(Math.max(16, Math.min(1.32 / pitch, 100000 / m)));
  gl.uniform1i(u('uPart'), 1); gl.bindVertexArray(skin); gl.drawArraysInstanced(gl.POINTS, 0, m, copies);
  gl.uniform1i(u('uPart'), 0); gl.bindVertexArray(all); gl.drawArrays(gl.POINTS, 0, n);
  if ((o.flow ?? 0.5) > 0) { gl.uniform1i(u('uPart'), 2); gl.bindVertexArray(none); gl.drawArrays(gl.POINTS, 0, 5200); }
  gl.disable(gl.DEPTH_TEST); gl.activeTexture(gl.TEXTURE0); gl.generateMipmap(gl.TEXTURE_2D);
  const gw = Math.max(1, sw >> 2), gh = Math.max(1, sh >> 2), glow = gl.createTexture(), halo = gl.createFramebuffer(); gl.activeTexture(gl.TEXTURE4); gl.bindTexture(gl.TEXTURE_2D, glow); gl.texStorage2D(gl.TEXTURE_2D, 1, deep ? gl.RGBA16F : gl.RGBA8, gw, gh);
  for (const k of [gl.TEXTURE_MIN_FILTER, gl.TEXTURE_MAG_FILTER]) gl.texParameteri(gl.TEXTURE_2D, k, gl.LINEAR); for (const k of [gl.TEXTURE_WRAP_S, gl.TEXTURE_WRAP_T]) gl.texParameteri(gl.TEXTURE_2D, k, gl.CLAMP_TO_EDGE);
  gl.bindVertexArray(none);
  if ((o.kind || 0) >= 2) { gl.bindFramebuffer(gl.FRAMEBUFFER, halo); gl.framebufferTexture2D(gl.FRAMEBUFFER, gl.COLOR_ATTACHMENT0, gl.TEXTURE_2D, glow, 0); gl.viewport(0, 0, gw, gh); gl.useProgram(bloom); gl.uniform2f(gl.getUniformLocation(bloom, 'uRes'), gw, gh); gl.uniform1i(gl.getUniformLocation(bloom, 'uSand'), 0); gl.drawArrays(gl.TRIANGLES, 0, 3); }
  gl.bindFramebuffer(gl.FRAMEBUFFER, null); gl.viewport(0, 0, W, H); u = use(stage, W, H, 1); gl.uniform1i(u('uGlow'), 4); gl.uniform1i(u('uSand'), 0); gl.uniform1i(u('uPlaster'), 3); gl.uniform1f(u('uGleam'), o.gleam ?? -2); gl.uniform1f(u('uBloom'), (o.kind || 0) >= 2 ? 1 : 0); gl.drawArrays(gl.TRIANGLES, 0, 3);
  const e = gl.getError(); if (e) say('GL 오류 ' + e);
}
// 견본용 글자. 앱에서는 Compose가 그린다. mm:12,ss:48처럼 준다.
function words(i, o) {
  if (o.mm === undefined) return; const d = document.createElement('div'), x = (i % COLS) * W, y = Math.floor(i / COLS) * H, s = W * 0.205, ink = o.room === 'day' ? '#1c1b1a' : '#f4f2ee';
  d.style.cssText = `position:absolute;left:${x}px;top:${y}px;width:${W}px;height:${H}px;color:${ink};font:${s}px Digits`;
  const two = v => String(v).padStart(2, '0'); d.innerHTML = `<div style="position:absolute;right:${W * 0.60}px;top:${H / 2 - s * 0.6}px;line-height:1.2;letter-spacing:-.02em">${two(o.mm)}</div><div style="position:absolute;left:${W * 0.60}px;top:${H / 2 - s * 0.6}px;line-height:1.2;letter-spacing:-.02em">${two(o.ss)}</div>`; document.body.append(d);
}
SHOTS.forEach((s, i) => { shot(DATA[i], s); words(i, s); });
