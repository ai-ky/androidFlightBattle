package com.reboundgame.skyrebound.manager

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.abs

class SensorManagerHelper(
    context: Context,
    private val onReboundTriggered: () -> Unit
) : SensorEventListener {

    private val sensorManager: SensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelerometer: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var lastX = 0f
    private var lastY = 0f
    private var lastZ = 0f
    private var lastUpdate: Long = 0

    // 搖晃偵測的參數設定
    private val shakeThreshold = 5.2f // 加速度變化量門檻 (m/s^2) - 降低以支援「輕輕加速」
    private val shakeInterval = 100L  // 採樣間隔 (毫秒)
    private var lastTriggerTime = 0L
    private val cooldownMs = 1500L     // 反彈技能冷卻時間

    fun start() {
        accelerometer?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    fun stop() {
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || event.sensor.type != Sensor.TYPE_ACCELEROMETER) return

        val currentTime = System.currentTimeMillis()
        val timeDifference = currentTime - lastUpdate

        if (timeDifference > shakeInterval) {
            val x = event.values[0]
            val y = event.values[1]
            val z = event.values[2]

            if (lastUpdate != 0L) {
                // 只要 X, Y, Z 任一方向偵測到輕微的加速度變化，即判定為搖晃
                val deltaX = abs(x - lastX)
                val deltaY = abs(y - lastY)
                val deltaZ = abs(z - lastZ)

                if (deltaX > shakeThreshold || deltaY > shakeThreshold || deltaZ > shakeThreshold) {
                    if (currentTime - lastTriggerTime > cooldownMs) {
                        lastTriggerTime = currentTime
                        onReboundTriggered()
                    }
                }
            }

            lastX = x
            lastY = y
            lastZ = z
            lastUpdate = currentTime
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // 不需要處理
    }

    // 獲取冷卻時間進度 (0.0 到 1.0)
    fun getCooldownProgress(): Float {
        val elapsed = System.currentTimeMillis() - lastTriggerTime
        return (elapsed.toFloat() / cooldownMs).coerceIn(0f, 1f)
    }
}
