package com.flux.hourglass.sound

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log

/** [Rustle]을 미디어 음량으로 들려준다. 켜 둔 동안만 스레드가 돈다. */
class RustlePlayer(private val kind: () -> Int, private val rush: () -> Float, private val slide: () -> Float) {
    @Volatile private var turn = 0
    private var going = false

    fun play(on: Boolean) { if (on == going) return; going = on; val mine = ++turn; if (on) Thread({ run(mine) }, "rustle").start() }

    private fun run(mine: Int) {
        val room = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(4096)
        val track = try {
            AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).setBufferSizeInBytes(room * 2).build()
        } catch (e: Exception) { Log.w("Hourglass", "모래 소리를 낼 수 없음", e); return }
        try {
            val maker = Rustle(RATE); val part = ShortArray(1024); track.play()
            // 끄면 뚝 끊지 않고 잦아든 뒤에 멈춘다.
            var tail = RATE / 2 / part.size
            while (turn == mine || tail-- > 0 && !maker.silent) { maker.fill(part, kind(), if (turn == mine) rush() else 0f, if (turn == mine) slide() else 0f); if (track.write(part, 0, part.size) < 0) break }
        } catch (e: IllegalStateException) { Log.w("Hourglass", "모래 소리가 끊김", e) } finally { track.release() }
    }

    private companion object { const val RATE = 32000 }
}
