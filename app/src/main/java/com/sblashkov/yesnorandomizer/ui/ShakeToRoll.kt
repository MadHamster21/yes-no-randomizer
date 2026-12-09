package com.sblashkov.yesnorandomizer.ui

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

@Composable
internal fun ShakeToRollEffect(
  manager: SensorManager?,
  accelerometer: Sensor?,
  lifecycle: Lifecycle,
  enabled: Boolean,
  sensitivity: ShakeSensitivity,
  onShake: () -> Unit
) {
  val currentOnShake by rememberUpdatedState(onShake)
  DisposableEffect(manager, accelerometer, lifecycle, enabled, sensitivity) {
    if (manager == null || accelerometer == null || !enabled) return@DisposableEffect onDispose {}

    var detector = ShakeDetector(sensitivity)
    val listener = object : SensorEventListener {
      override fun onSensorChanged(event: SensorEvent) {
        val values = event.values
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
          detector.update(event.timestamp / 1_000_000, values[0], values[1], values[2])
        ) currentOnShake()
      }

      override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> {
          detector = ShakeDetector(sensitivity)
          manager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_GAME)
        }

        Lifecycle.Event.ON_PAUSE -> manager.unregisterListener(listener)
        else -> Unit
      }
    }
    lifecycle.addObserver(observer)
    onDispose {
      lifecycle.removeObserver(observer)
      manager.unregisterListener(listener)
    }
  }
}
