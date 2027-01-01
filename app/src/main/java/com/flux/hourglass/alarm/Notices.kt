package com.flux.hourglass.alarm

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.flux.hourglass.EndSignal
import com.flux.hourglass.MainActivity
import com.flux.hourglass.R
import com.flux.hourglass.TimerPreferences
import com.flux.hourglass.timer.Phase
import com.flux.hourglass.timer.Timer
import com.flux.hourglass.ui.spoken
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/** 앱이 보이지 않을 때의 알림. 재는 동안에는 남은 시간을, 끝나면 소리와 함께 끝을 알린다. */
object Notices {
    private const val GOING = 1; private const val ENDED = 2

    fun allowed(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) && NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** 지금 판에 맞춰 '재는 중' 알림을 띄우거나 지운다. */
    @Suppress("MissingPermission") fun sync(context: Context, timer: Timer) {
        val run = timer.run.value; val shown = NotificationManagerCompat.from(context)
        if (timer.visible || run.phase == Phase.SETUP || run.phase == Phase.DONE) { shown.cancel(GOING); if (run.phase != Phase.DONE) shown.cancel(ENDED); return }
        if (!allowed(context)) return
        channels(context)
        val b = NotificationCompat.Builder(context, "going").setSmallIcon(R.drawable.ic_notice).setContentIntent(open(context)).setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        if (run.phase == Phase.RUNNING) b.setContentTitle(context.getString(R.string.notice_going, context.spoken(run.total))).setWhen(timer.endWall()).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
            .setTimeoutAfter(timer.remaining() + 2000).addAction(0, context.getString(R.string.pause), act(context, AlarmReceiver.PAUSE, 2))
        else b.setContentTitle(context.getString(R.string.notice_held, context.spoken(run.held))).setShowWhen(false).addAction(0, context.getString(R.string.resume), act(context, AlarmReceiver.RESUME, 3))
        b.addAction(0, context.getString(R.string.stop), act(context, AlarmReceiver.STOP, 4))
        shown.notify(GOING, b.build())
    }

    fun clear(context: Context) = NotificationManagerCompat.from(context).run { cancel(GOING); cancel(ENDED) }

    /** 시간이 다 됐다고 알린다. 알림이 꺼져 있으면 [receiver]가 버티는 동안 소리만이라도 낸다. */
    @Suppress("MissingPermission") fun ended(context: Context, receiver: BroadcastReceiver? = null) {
        val signal = try { runBlocking { TimerPreferences.observeHabits(context).first().signal } } catch (e: Exception) { Log.w("Hourglass", "설정을 읽지 못해 소리로 알린다", e); EndSignal.SOUND }
        NotificationManagerCompat.from(context).cancel(GOING)
        if (!allowed(context)) {
            Log.i("Hourglass", "알림이 꺼져 있어 소리만 낸다")
            if (signal == EndSignal.QUIET) return
            val wait = receiver?.goAsync(); Chime.once(context, signal) { wait?.finish() }; return
        }
        channels(context)
        val b = NotificationCompat.Builder(context, channel(signal)).setSmallIcon(R.drawable.ic_notice).setContentTitle(context.getString(R.string.notice_ended)).setContentText(context.spoken(Timer.of(context).run.value.total))
            .setContentIntent(open(context)).setAutoCancel(true).setCategory(NotificationCompat.CATEGORY_ALARM).setPriority(NotificationCompat.PRIORITY_MAX).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        if (Build.VERSION.SDK_INT < 26) { if (signal == EndSignal.SOUND) b.setSound(sound(context), AudioManager.STREAM_ALARM); if (signal != EndSignal.QUIET) b.setVibrate(Chime.BEAT) }
        val n = b.build()
        // 치울 때까지 되풀이해 울리되 1분이 지나면 소리를 멈춘다.
        if (Build.VERSION.SDK_INT >= 26 && signal != EndSignal.QUIET) { n.flags = n.flags or Notification.FLAG_INSISTENT; Chime.hush(context, Chime.LAST) }
        NotificationManagerCompat.from(context).notify(ENDED, n); Log.i("Hourglass", "끝 알림을 띄움: $signal")
    }

    /** 끝났다는 알림이 아직 떠 있는지 */
    fun ringing(context: Context) = context.getSystemService(NotificationManager::class.java).activeNotifications.any { it.id == ENDED }

    /** 끝났다는 것을 소리 없이 남긴다. 울리던 알림은 이것으로 바뀐다. */
    @Suppress("MissingPermission") fun quiet(context: Context) {
        val timer = Timer.of(context); if (timer.visible || timer.run.value.phase != Phase.DONE || !allowed(context)) return
        channels(context); val shown = NotificationManagerCompat.from(context); shown.cancel(ENDED)
        shown.notify(ENDED, NotificationCompat.Builder(context, channel(EndSignal.QUIET)).setSmallIcon(R.drawable.ic_notice).setContentTitle(context.getString(R.string.notice_ended)).setContentText(context.spoken(timer.run.value.total)).setContentIntent(open(context)).setAutoCancel(true).setSilent(true).build())
    }

    private fun channel(s: EndSignal) = when (s) { EndSignal.SOUND -> "end_sound"; EndSignal.VIBRATE -> "end_vibrate"; EndSignal.QUIET -> "end_quiet" }
    private fun sound(context: Context) = Uri.parse("android.resource://${context.packageName}/${R.raw.chime}")

    private fun channels(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val m = context.getSystemService(NotificationManager::class.java)
        val loud = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        m.createNotificationChannels(listOf(
            NotificationChannel("going", context.getString(R.string.channel_going), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) },
            NotificationChannel("end_sound", context.getString(R.string.channel_end_sound), NotificationManager.IMPORTANCE_HIGH).apply { setSound(sound(context), loud); enableVibration(true); vibrationPattern = Chime.BEAT; lockscreenVisibility = Notification.VISIBILITY_PUBLIC },
            NotificationChannel("end_vibrate", context.getString(R.string.channel_end_vibrate), NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null); enableVibration(true); vibrationPattern = Chime.BEAT; lockscreenVisibility = Notification.VISIBILITY_PUBLIC },
            NotificationChannel("end_quiet", context.getString(R.string.channel_end_quiet), NotificationManager.IMPORTANCE_DEFAULT).apply { setSound(null, null); enableVibration(false) },
        ))
    }

    private fun open(context: Context) = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    private fun act(context: Context, action: String, code: Int) = PendingIntent.getBroadcast(context, code, Intent(context, AlarmReceiver::class.java).setAction(action), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}
