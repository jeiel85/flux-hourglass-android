package com.flux.hourglass

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

val Context.timerDataStore: DataStore<Preferences> by preferencesDataStore(name = "timer_prefs")

/** 유리 안에 든 것. 이름은 1.x에서 저장한 값과 이어져야 해서 바꾸지 않는다. */
enum class DisplayMode {
    /** 모래 */ SAND,
    /** 쇠구슬 (1.x의 LED) */ LED,
    /** 움직이면 빛나는 밤바다 모래 (1.x의 물) */ WATER,
    /** 떨어지며 식는 불씨 (1.x의 불) */ FIRE;
    companion object {
        fun parse(s: String?): DisplayMode = when (s) {
            "LED" -> LED
            "WATER" -> WATER
            "FIRE" -> FIRE
            else -> SAND
        }
    }
}

/** 끝났을 때 알리는 방법 */
enum class EndSignal { SOUND, VIBRATE, QUIET }
/** 방의 밝기 */
enum class RoomLight { SYSTEM, DAY, NIGHT }

/** 2.0에서 더한 설정 */
data class Habits(
    val signal: EndSignal = EndSignal.SOUND,
    val light: RoomLight = RoomLight.SYSTEM,
    /** 모래 흐르는 소리 */
    val rustle: Boolean = false,
    /** 남은 시간을 늘 보인다. 끄면 화면을 건드렸을 때만 보인다. */
    val digits: Boolean = true,
    /** 기기를 뒤집으면 모래시계도 뒤집힌 것으로 본다. */
    val flip: Boolean = true,
)

object TimerPreferenceKeys {
    val LAST_HOURS = intPreferencesKey("last_hours")
    val LAST_MINUTES = intPreferencesKey("last_minutes")
    val LAST_SECONDS = intPreferencesKey("last_seconds")
    val LAST_MODE = stringPreferencesKey("last_mode")
    /** 1.x의 기울기 0점. 2.0은 중력의 방향을 그대로 써서 0점이 필요 없다. 옛 값은 지우지 않는다. */
    val CALIBRATION_X = intPreferencesKey("calibration_x")
    val CALIBRATION_Y = intPreferencesKey("calibration_y")
    val CALIBRATION_Z = intPreferencesKey("calibration_z")
    val SANDBOX_GRAVITY_SCALE = floatPreferencesKey("sandbox_gravity_scale")
    val SANDBOX_PARTICLE_SIZE = floatPreferencesKey("sandbox_particle_size")
    /** 1.x의 알갱이 수. 2.0에서는 알갱이 굵기가 수를 정해서 읽지 않는다. */
    val SANDBOX_PARTICLE_COUNT = floatPreferencesKey("sandbox_particle_count")
    val SIGNAL = stringPreferencesKey("end_signal")
    val LIGHT = stringPreferencesKey("room_light")
    val RUSTLE = booleanPreferencesKey("rustle")
    val DIGITS = booleanPreferencesKey("digits")
    val FLIP = booleanPreferencesKey("flip")
}

/** 기울기에 얼마나 민감한지와 알갱이의 굵기. 1.x의 조절판에서 이어받는다. */
data class SandboxSettings(
    val gravityScale: Float = 1.0f,
    val particleSize: Float = 1.0f,
)

data class LastDuration(
    val hours: Int,
    val minutes: Int,
    val seconds: Int,
    val mode: DisplayMode = DisplayMode.SAND,
)

object TimerPreferences {
    private val DEFAULT = LastDuration(hours = 0, minutes = 1, seconds = 0, mode = DisplayMode.SAND)

    fun observe(context: Context): Flow<LastDuration> =
        context.timerDataStore.data.map { prefs ->
            LastDuration(
                hours = (prefs[TimerPreferenceKeys.LAST_HOURS] ?: DEFAULT.hours).coerceIn(0, 99),
                minutes = (prefs[TimerPreferenceKeys.LAST_MINUTES] ?: DEFAULT.minutes).coerceIn(0, 59),
                seconds = (prefs[TimerPreferenceKeys.LAST_SECONDS] ?: DEFAULT.seconds).coerceIn(0, 59),
                mode = DisplayMode.parse(prefs[TimerPreferenceKeys.LAST_MODE]),
            )
        }

    suspend fun save(context: Context, hours: Int, minutes: Int, seconds: Int, mode: DisplayMode) {
        context.timerDataStore.edit { prefs ->
            prefs[TimerPreferenceKeys.LAST_HOURS] = hours.coerceIn(0, 99)
            prefs[TimerPreferenceKeys.LAST_MINUTES] = minutes.coerceIn(0, 59)
            prefs[TimerPreferenceKeys.LAST_SECONDS] = seconds.coerceIn(0, 59)
            prefs[TimerPreferenceKeys.LAST_MODE] = mode.name
        }
    }

    fun observeSandbox(context: Context): Flow<SandboxSettings> =
        context.timerDataStore.data.map { prefs ->
            SandboxSettings(
                gravityScale = prefs[TimerPreferenceKeys.SANDBOX_GRAVITY_SCALE] ?: 1.0f,
                particleSize = prefs[TimerPreferenceKeys.SANDBOX_PARTICLE_SIZE] ?: 1.0f,
            )
        }

    suspend fun saveSandbox(context: Context, settings: SandboxSettings) {
        context.timerDataStore.edit { prefs ->
            prefs[TimerPreferenceKeys.SANDBOX_GRAVITY_SCALE] = settings.gravityScale
            prefs[TimerPreferenceKeys.SANDBOX_PARTICLE_SIZE] = settings.particleSize
        }
    }

    fun observeHabits(context: Context): Flow<Habits> = context.timerDataStore.data.map { p ->
        Habits(
            EndSignal.entries.firstOrNull { it.name == p[TimerPreferenceKeys.SIGNAL] } ?: EndSignal.SOUND,
            RoomLight.entries.firstOrNull { it.name == p[TimerPreferenceKeys.LIGHT] } ?: RoomLight.SYSTEM,
            p[TimerPreferenceKeys.RUSTLE] ?: false, p[TimerPreferenceKeys.DIGITS] ?: true, p[TimerPreferenceKeys.FLIP] ?: true,
        )
    }

    suspend fun saveHabits(context: Context, h: Habits) {
        context.timerDataStore.edit { p ->
            p[TimerPreferenceKeys.SIGNAL] = h.signal.name; p[TimerPreferenceKeys.LIGHT] = h.light.name
            p[TimerPreferenceKeys.RUSTLE] = h.rustle; p[TimerPreferenceKeys.DIGITS] = h.digits; p[TimerPreferenceKeys.FLIP] = h.flip
        }
    }
}
