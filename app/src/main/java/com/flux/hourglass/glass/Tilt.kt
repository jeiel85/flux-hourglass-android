package com.flux.hourglass.glass

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface

/** 가속도계를 [Level]에 이어 준다. [spin]은 화면이 기기에서 돌아가 있는 정도(Surface.ROTATION_*). */
class Tilt(context: Context, private val spin: () -> Int, private val onFlip: () -> Unit, private val onJolt: (Float) -> Unit) : SensorEventListener {
    private val manager = context.getSystemService(SensorManager::class.java)
    private val sensor = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private var last = 0L
    val level = Level()
    /** 가속도계가 없는 기기에서는 뒤집기를 쓸 수 없다. */
    val works get() = sensor != null

    fun start() { last = 0; level.restart(); sensor?.let { manager?.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) } }
    fun stop() { manager?.unregisterListener(this) }

    override fun onSensorChanged(e: SensorEvent) {
        val dt = if (last == 0L) 0.02f else ((e.timestamp - last) / 1e9f).coerceIn(0.001f, 0.2f); last = e.timestamp
        val x = e.values[0]; val y = e.values[1]
        // 기기의 축을 지금 화면의 축으로 옮긴다.
        val (sx, sy) = when (spin()) { Surface.ROTATION_90 -> -y to x; Surface.ROTATION_180 -> -x to -y; Surface.ROTATION_270 -> y to -x; else -> x to y }
        level.feed(sx, sy, e.values[2], dt)
        if (level.flipped) onFlip(); if (level.jolt > 0) onJolt(level.jolt)
    }
    override fun onAccuracyChanged(s: Sensor?, accuracy: Int) = Unit
}
