package com.flux.hourglass.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import com.flux.hourglass.EndSignal
import com.flux.hourglass.R

/** 끝을 알리는 유리 소리와 진동. 알람 음량을 따른다. */
class Chime(private val context: Context) {
    private var player: MediaPlayer? = null
    private val hand = Handler(Looper.getMainLooper())

    /** 멈추라고 할 때까지, 길어도 1분 동안 울린다. */
    fun ring(signal: EndSignal) {
        stop(); if (signal == EndSignal.QUIET) return
        if (signal == EndSignal.SOUND) player = play(context, true) {}
        shake(context, 0); hand.postDelayed(::stop, LAST)
    }

    fun stop() { hand.removeCallbacksAndMessages(null); player?.let { try { it.stop() } catch (_: IllegalStateException) { /* 이미 멈춤 */ }; it.release() }; player = null; context.getSystemService(Vibrator::class.java)?.cancel() }

    companion object {
        /** 끝을 알리는 동안(ms) */
        const val LAST = 60_000L
        val BEAT = longArrayOf(0, 90, 180, 90, 180, 260, 2400)
        private val LOUD = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()

        private fun play(context: Context, loop: Boolean, done: () -> Unit): MediaPlayer? = try {
            MediaPlayer().apply {
                setAudioAttributes(LOUD); context.resources.openRawResourceFd(R.raw.chime).use { setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                isLooping = loop; setOnCompletionListener { it.release(); done() }; setOnErrorListener { p, a, b -> Log.w("Hourglass", "소리를 내지 못함 $a/$b"); p.release(); done(); true }; prepare(); start()
            }
        } catch (e: Exception) { Log.w("Hourglass", "소리를 내지 못함", e); done(); null }

        private fun shake(context: Context, repeat: Int) {
            val v = context.getSystemService(Vibrator::class.java) ?: return; if (!v.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(BEAT, repeat), LOUD) else @Suppress("DEPRECATION") v.vibrate(BEAT, repeat, LOUD)
        }

        /** 화면도 알림도 없을 때 한 번만 울린다. */
        fun once(context: Context, signal: EndSignal, done: () -> Unit) { shake(context, -1); if (signal == EndSignal.SOUND) play(context, false, done) else done() }

        /** [after]밀리초 뒤에 울리던 알림을 조용한 알림으로 바꾼다. */
        fun hush(context: Context, after: Long) {
            val to = PendingIntent.getBroadcast(context, 5, Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.HUSH), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val m = context.getSystemService(AlarmManager::class.java); val at = SystemClock.elapsedRealtime() + after
            try { if (Alarms.exact(context)) m.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, to) else m.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, to) } catch (e: SecurityException) { Log.w("Hourglass", "소리를 멈출 알람을 걸지 못함", e) }
        }
    }
}
