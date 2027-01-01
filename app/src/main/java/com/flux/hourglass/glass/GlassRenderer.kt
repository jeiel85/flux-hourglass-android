package com.flux.hourglass.glass

import android.content.res.AssetManager
import android.opengl.GLES30.*
import com.flux.hourglass.sand.SandSim
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 유리와 모래를 그린다. OpenGL ES 3.0.
 * 순서: 모래의 몸 → 겉면의 알갱이 → 앞면과 나는 알갱이 → 목의 줄기 (여기까지 모래 판) → 번짐(빛나는 재료만) → 벽·그림자·유리.
 * tools/glass/preview.js가 같은 셰이더를 같은 순서로 그린다. 한쪽을 고치면 다른 쪽도 고친다.
 */
class GlassRenderer(private val assets: AssetManager) {
    private class Program(val id: Int) {
        private val at = HashMap<String, Int>()
        private fun loc(name: String) = at.getOrPut(name) { glGetUniformLocation(id, name) }
        fun set(name: String, v: Float) = glUniform1f(loc(name), v)
        fun set(name: String, v: Int) = glUniform1i(loc(name), v)
        fun set(name: String, a: Float, b: Float) = glUniform2f(loc(name), a, b)
        fun set(name: String, a: Float, b: Float, c: Float, d: Float) = glUniform4f(loc(name), a, b, c, d)
        fun set3(name: String, v: FloatArray) = glUniform3f(loc(name), v[0], v[1], v[2])
    }

    /** 장면마다 새로 채우는 알갱이 명단 */
    private class Crowd {
        val vao = IntArray(1).also { glGenVertexArrays(1, it, 0) }[0]; private val vbo = IntArray(1).also { glGenBuffers(1, it, 0) }[0]
        var count = 0; private var room = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer()
        init {
            glBindVertexArray(vao); glBindBuffer(GL_ARRAY_BUFFER, vbo)
            for (k in 0..1) { glEnableVertexAttribArray(k); glVertexAttribPointer(k, 4, GL_FLOAT, false, 32, k * 16) }
            glBindVertexArray(0)
        }
        fun put(v: FloatArray, n: Int) {
            count = n; val size = n * SandSim.STRIDE
            if (room.capacity() < size) room = ByteBuffer.allocateDirect(v.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            (room.clear() as FloatBuffer).put(v, 0, size); room.position(0)
            glBindBuffer(GL_ARRAY_BUFFER, vbo); glBufferData(GL_ARRAY_BUFFER, size * 4, room, GL_STREAM_DRAW)
        }
    }

    private lateinit var bed: Program; private lateinit var grain: Program; private lateinit var stage: Program; private lateinit var bloom: Program
    private lateinit var all: Crowd; private lateinit var skin: Crowd
    private var none = 0; private var deep = false
    private var sand = 0; private var depth = 0; private var board = 0; private var dens = 0; private var tops = 0; private var plaster = 0
    private var glow = 0; private var halo = 0
    private var width = 0; private var height = 0
    private var of: SandSim? = null; private var skipped = 0
    private var body = FloatArray(0); private val face = FloatArray(SKIN * SandSim.STRIDE); private var thick = ByteArray(0); private var thickBuffer = ByteBuffer.allocateDirect(1)
    private val high = FloatArray(2 * SandSim.TOPS); private val highBuffer = ByteBuffer.allocateDirect(high.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

    /** 처음 그리기까지 남은 준비. 셰이더를 엮고 벽을 굽는 일은 느린 기기에서 몇 초씩 걸려, 한꺼번에 하면 그동안 앱의 글자까지 멈춘다. */
    private val chores = ArrayDeque<() -> Unit>()
    /** 벽을 굽는 데 걸린 시간(ns). 늘 같은 일이라 그래픽 장치의 빠르기를 잰 셈이 된다. 셰이더를 마저 엮느라 느린 첫 띠는 빼고 센다. */
    var baking = 0L; private set

    /** 문맥이 새로 생길 때마다 부른다. 이어서 [prepare]가 false를 줄 때까지 불러야 그릴 수 있다. */
    fun start() {
        sand = 0; glow = 0; of = null; width = 0; baking = 0
        val version = IntArray(2).also { glGetIntegerv(GL_MAJOR_VERSION, it, 0); glGetIntegerv(GL_MINOR_VERSION, it, 1) }; val extra = glGetString(GL_EXTENSIONS).orEmpty()
        deep = version[0] > 3 || version[0] == 3 && version[1] >= 2 || "EXT_color_buffer_half_float" in extra || "EXT_color_buffer_float" in extra
        all = Crowd(); skin = Crowd(); none = IntArray(1).also { glGenVertexArrays(1, it, 0) }[0]
        dens = texture(GL_LINEAR); tops = texture(GL_LINEAR); glTexStorage2D(GL_TEXTURE_2D, 1, GL_R16F, SandSim.TOPS, 2)
        glDisable(GL_BLEND); glDisable(GL_CULL_FACE); glDisable(GL_SCISSOR_TEST)
        chores.clear()
        chores += { bed = program("quad.vert", "bed.frag") }; chores += { grain = program("grain.vert", "grain.frag") }
        chores += { stage = program("quad.vert", "stage.frag") }; chores += { bloom = program("quad.vert", "glow.frag") }
        chores += ::bakePlaster
    }

    /** 남은 준비를 하나 한다. 남은 것이 없었으면 false. 셰이더가 안 되는 기기에서는 예외를 낸다. */
    fun prepare(): Boolean { (chores.removeFirstOrNull() ?: return false)(); return true }

    /** 준비하는 동안 보여 줄 빈 벽 */
    fun blank() { glBindFramebuffer(GL_FRAMEBUFFER, 0); glClearColor(0.1f, 0.1f, 0.1f, 1f); glClear(GL_COLOR_BUFFER_BIT) }

    /** 벽의 결은 늘 같아서 한 번만 구워 둔다. 장면마다 셈하면 그리는 품의 큰 몫을 여기에 쓴다. 굽는 일은 띠로 나누어 남은 준비에 넣는다. */
    private fun bakePlaster() {
        val p = program("quad.vert", "plaster.frag"); val t = texture(GL_LINEAR_MIPMAP_NEAREST); val fbo = IntArray(1).also { glGenFramebuffers(1, it, 0) }
        for (k in intArrayOf(GL_TEXTURE_WRAP_S, GL_TEXTURE_WRAP_T)) glTexParameteri(GL_TEXTURE_2D, k, GL_MIRRORED_REPEAT)
        glTexStorage2D(GL_TEXTURE_2D, 12, GL_R8, BAKED, BAKED)
        glBindFramebuffer(GL_FRAMEBUFFER, fbo[0]); glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, t, 0)
        check(glCheckFramebufferStatus(GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE) { "벽의 결을 구울 판을 만들지 못함" }
        for (k in 0 until STRIPS) chores += {
            val from = System.nanoTime()
            glBindFramebuffer(GL_FRAMEBUFFER, fbo[0]); glViewport(0, 0, BAKED, BAKED); glEnable(GL_SCISSOR_TEST); glScissor(0, k * (BAKED / STRIPS), BAKED, BAKED / STRIPS)
            glBindVertexArray(none); glUseProgram(p.id); p.set("uRes", BAKED.toFloat(), BAKED.toFloat()); glDrawArrays(GL_TRIANGLES, 0, 3); glDisable(GL_SCISSOR_TEST); glFinish()
            if (k > 0) baking += System.nanoTime() - from
        }
        chores += {
            glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D, t); glGenerateMipmap(GL_TEXTURE_2D)
            glBindFramebuffer(GL_FRAMEBUFFER, 0); glDeleteFramebuffers(1, fbo, 0); glDeleteProgram(p.id); plaster = t
        }
    }

    private fun texture(small: Int): Int {
        val t = IntArray(1).also { glGenTextures(1, it, 0) }[0]; glBindTexture(GL_TEXTURE_2D, t)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, small); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
        return t
    }

    fun resize(w: Int, h: Int) {
        width = w; height = h
        if (sand != 0) { glDeleteTextures(2, intArrayOf(sand, glow), 0); glDeleteRenderbuffers(1, intArrayOf(depth), 0); glDeleteFramebuffers(2, intArrayOf(board, halo), 0) }
        glActiveTexture(GL_TEXTURE0); sand = texture(GL_LINEAR_MIPMAP_LINEAR)
        glTexStorage2D(GL_TEXTURE_2D, 32 - Integer.numberOfLeadingZeros(maxOf(w, h)), if (deep) GL_RGBA16F else GL_RGBA8, w, h)
        board = IntArray(1).also { glGenFramebuffers(1, it, 0) }[0]; depth = IntArray(1).also { glGenRenderbuffers(1, it, 0) }[0]
        glBindFramebuffer(GL_FRAMEBUFFER, board); glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, sand, 0)
        glBindRenderbuffer(GL_RENDERBUFFER, depth); glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH_COMPONENT24, w, h); glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, depth)
        check(glCheckFramebufferStatus(GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE) { "그릴 판을 만들지 못함" }
        glActiveTexture(GL_TEXTURE4); glow = texture(GL_LINEAR); glTexStorage2D(GL_TEXTURE_2D, 1, if (deep) GL_RGBA16F else GL_RGBA8, soft(w), soft(h))
        halo = IntArray(1).also { glGenFramebuffers(1, it, 0) }[0]; glBindFramebuffer(GL_FRAMEBUFFER, halo); glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, glow, 0)
        check(glCheckFramebufferStatus(GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE) { "번짐을 그릴 판을 만들지 못함" }
    }

    /** [asideBy]는 유리를 옆으로 비켜 세우는 거리(화면 너비의 몫). */
    fun draw(s: Scene, time: Float, asideBy: Float) {
        val sim = s.sim ?: run { blank(); return }
        load(sim)
        val look = Look.of(s.kind); val w = width.toFloat(); val h = height.toFloat()
        val unit = unit(w, h) * s.zoom; val ex = w * (0.5f - asideBy * s.aside); val pitch = sim.pitch; val dw = sim.densityWidth(); val dh = sim.densityHeight()
        fun use(p: Program) {
            glUseProgram(p.id)
            p.set("uRes", w, h); p.set("uEye", ex, h / 2, unit, (0.17f + 0.16f * s.leanY).coerceIn(0.05f, 0.34f))
            p.set("uTurn", cos(s.turn), sin(s.turn)); p.set("uRoom", cos(s.room), sin(s.room)); p.set("uLean", (-s.leanX * 1.4f).coerceIn(-0.6f, 0.6f), (s.leanY * 1.4f).coerceIn(-0.6f, 0.6f))
            p.set("uTime", time); p.set("uGrain", pitch * 1.12f); p.set("uDens", 1 / (pitch * dw), 1 / (pitch * 0.8660254f * dh), 0.5f + 0.25f / dw, 0.5f); p.set("uDensity", 1); p.set("uTops", 2); p.set("uDown", s.downX, s.downY); p.set("uKind", s.kind)
            p.set3("uHueA", look.a); p.set3("uHueB", look.b); p.set3("uHueC", look.c)
            val day = s.day.coerceIn(0f, 1f); val wall = FloatArray(4) { Look.NIGHT[it] + (Look.DAY[it] - Look.NIGHT[it]) * day }
            p.set("uWall", wall[0], wall[1], wall[2], wall[3])
        }
        glBindFramebuffer(GL_FRAMEBUFFER, board); glViewport(0, 0, width, height); glClearColor(0f, 0f, 0f, 0f); glDepthMask(true); glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT); glEnable(GL_DEPTH_TEST)
        glBindVertexArray(none); use(bed); glDrawArrays(GL_TRIANGLES, 0, 3)
        use(grain); grain.set("uStream", s.downX, s.downY, 0f, s.flow)
        grain.set("uPart", 1); glBindVertexArray(skin.vao); glDrawArraysInstanced(GL_POINTS, 0, skin.count, copies(skin.count, pitch))
        grain.set("uPart", 0); glBindVertexArray(all.vao); glDrawArrays(GL_POINTS, 0, all.count)
        if (s.flow > 0.01f) { grain.set("uPart", 2); glBindVertexArray(none); glDrawArrays(GL_POINTS, 0, 5200) }
        glDisable(GL_DEPTH_TEST); glInvalidateFramebuffer(GL_FRAMEBUFFER, 1, intArrayOf(GL_DEPTH_ATTACHMENT), 0)
        glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D, sand); glGenerateMipmap(GL_TEXTURE_2D)
        glBindVertexArray(none); val shines = s.kind >= 2
        if (shines) { glBindFramebuffer(GL_FRAMEBUFFER, halo); glViewport(0, 0, soft(width), soft(height)); glUseProgram(bloom.id); bloom.set("uRes", soft(width).toFloat(), soft(height).toFloat()); bloom.set("uSand", 0); glDrawArrays(GL_TRIANGLES, 0, 3) }
        glBindFramebuffer(GL_FRAMEBUFFER, 0); glViewport(0, 0, width, height)
        use(stage); stage.set("uSand", 0); glActiveTexture(GL_TEXTURE3); glBindTexture(GL_TEXTURE_2D, plaster); stage.set("uPlaster", 3); glActiveTexture(GL_TEXTURE4); glBindTexture(GL_TEXTURE_2D, glow); stage.set("uGlow", 4); stage.set("uGleam", s.gleam); stage.set("uBloom", if (shines) 1f else 0f); glDrawArrays(GL_TRIANGLES, 0, 3)
    }

    private fun load(sim: SandSim) {
        val w = sim.densityWidth(); val h = sim.densityHeight()
        glActiveTexture(GL_TEXTURE1); glBindTexture(GL_TEXTURE_2D, dens); glPixelStorei(GL_UNPACK_ALIGNMENT, 1)
        if (of !== sim) {
            of = sim; sim.changed = 1000; body = FloatArray(sim.max * SandSim.STRIDE); thick = ByteArray(w * h); thickBuffer = ByteBuffer.allocateDirect(w * h)
            glTexImage2D(GL_TEXTURE_2D, 0, GL_R8, w, h, 0, GL_RED, GL_UNSIGNED_BYTE, null)
        }
        all.put(body, sim.pack(body)); skin.put(face, sim.packSurface(face, 5))
        // 알갱이 몇이 옮겨 앉은 것은 몇 장 모아 한 번에 잰다.
        if (sim.changed == 0 || sim.changed < 40 && ++skipped < 4) return
        sim.changed = 0; skipped = 0; sim.density(thick); thickBuffer.clear(); thickBuffer.put(thick); thickBuffer.position(0)
        glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, w, h, GL_RED, GL_UNSIGNED_BYTE, thickBuffer)
        sim.tops(high); highBuffer.clear(); highBuffer.put(high); highBuffer.position(0); glActiveTexture(GL_TEXTURE2); glBindTexture(GL_TEXTURE_2D, tops); glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, SandSim.TOPS, 2, GL_RED, GL_FLOAT, highBuffer)
    }

    private fun program(vert: String, frag: String): Program {
        fun read(name: String) = assets.open("glass/$name").bufferedReader().use { it.readText() }
        val head = "#version 300 es\nprecision highp float;precision highp int;precision highp sampler2D;\n" + read("common.glsl")
        fun shader(type: Int, name: String): Int {
            val id = glCreateShader(type); glShaderSource(id, head + read(name)); glCompileShader(id)
            check(IntArray(1).also { glGetShaderiv(id, GL_COMPILE_STATUS, it, 0) }[0] == GL_TRUE) { "$name: ${glGetShaderInfoLog(id)}" }
            return id
        }
        val id = glCreateProgram(); glAttachShader(id, shader(GL_VERTEX_SHADER, vert)); glAttachShader(id, shader(GL_FRAGMENT_SHADER, frag)); glLinkProgram(id)
        check(IntArray(1).also { glGetProgramiv(id, GL_LINK_STATUS, it, 0) }[0] == GL_TRUE) { "$vert+$frag: ${glGetProgramInfoLog(id)}" }
        return Program(id)
    }

    companion object {
        private const val SKIN = 12000; private const val BAKED = 2048; private const val STRIPS = 8
        /** 겉면의 알갱이 하나를 둘레에 몇 번 옮겨 심을지. 둘레를 다 채울 만큼 심되, 모두 10만을 넘지 않는다. */
        private fun copies(count: Int, pitch: Float) = min(1.32f / pitch, 100_000f / count.coerceAtLeast(1)).coerceAtLeast(16f).roundToInt()
        /** 번짐을 그리는 판의 크기 */
        private fun soft(size: Int) = maxOf(1, size / 4)
        /** 유리 단위 하나의 길이(px). 유리가 화면에 꽉 차게 잡는다. */
        fun unit(w: Float, h: Float) = min(h / 2 / Scene.TALL, w / 2 / Scene.WIDE)
    }
}

/** 재료의 색 셋(바탕 둘과 드물게 섞이는 밝은 알갱이)과 방의 빛. tools/glass/preview.js와 같다. */
internal class Look(val a: FloatArray, val b: FloatArray, val c: FloatArray) {
    companion object {
        private val ALL = listOf(
            Look(floatArrayOf(0.86f, 0.66f, 0.42f), floatArrayOf(0.70f, 0.47f, 0.26f), floatArrayOf(0.98f, 0.93f, 0.84f)),
            Look(floatArrayOf(0.86f, 0.87f, 0.90f), floatArrayOf(0.80f, 0.81f, 0.85f), floatArrayOf(0.9f, 0.9f, 0.92f)),
            Look(floatArrayOf(0.034f, 0.040f, 0.052f), floatArrayOf(0.018f, 0.022f, 0.032f), floatArrayOf(0.10f, 0.12f, 0.15f)),
            Look(floatArrayOf(0.13f, 0.122f, 0.118f), floatArrayOf(0.060f, 0.056f, 0.055f), floatArrayOf(0.30f, 0.29f, 0.28f)),
        )
        /** 벽의 밝은 곳, 어두운 곳, 그림자 세기, 노출 */
        val NIGHT = floatArrayOf(0.115f, 0.016f, 0.80f, 1.25f); val DAY = floatArrayOf(0.80f, 0.42f, 0.62f, 0.92f)
        fun of(kind: Int) = ALL[kind.coerceIn(0, ALL.lastIndex)]
    }
}
