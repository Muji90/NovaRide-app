// ============================================================================
// ShakeDetector.java  -  SENSOR REQUIREMENT (ACCELEROMETER -> SOS)
// ----------------------------------------------------------------------------
// Listens to the phone's accelerometer. When the total force is above 2.5 g
// it calls onShake(), which MapActivity uses to open the SOS dialog.
// Lifecycle: MapActivity calls start() in onResume() and stop() in onPause()
// so the sensor is OFF when the screen isn't visible (saves battery).
// Q: "How does shake-to-SOS work?" -> read x,y,z, convert to g, compute
// magnitude sqrt(x^2+y^2+z^2), compare with 2.5 g, 1.5 s cooldown.
// ============================================================================
package com.example.novaride;

import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;

// Implements SensorEventListener = Android calls onSensorChanged() every time
// new accelerometer data arrives.
public class ShakeDetector implements SensorEventListener {

    // Callback interface: the screen that uses the detector decides WHAT happens
    // on a shake (MapActivity shows SOS). Keeps the detector reusable.
    public interface OnShakeListener {
        void onShake();
    }

    // 2.5 g threshold: normal handling is ~1 g; a firm shake goes well above 2.5.
    private static final float SHAKE_THRESHOLD_G = 2.5f;

    // Cooldown of 1.5 s so one shake gesture doesn't trigger SOS several times.
    private static final long SHAKE_COOLDOWN_MS = 1500;

    private final OnShakeListener listener;

    // Time (ms) of the last accepted shake, used for the cooldown.
    private long lastShakeTime = 0;

    public ShakeDetector(OnShakeListener listener) {
        this.listener = listener;
    }

    // Registers for accelerometer updates. Returns false if the phone/emulator
    // has no accelerometer, so the caller can handle it gracefully.
    public boolean start(SensorManager sensorManager) {
        if (sensorManager == null) return false;

        Sensor accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        if (accelerometer == null) return false;

        // SENSOR_DELAY_UI = update rate suitable for UI (not too fast, saves battery).
        sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_UI);
        return true;
    }

    // Unregister the listener - MUST be done in onPause to avoid battery drain.
    public void stop(SensorManager sensorManager) {
        if (sensorManager != null) sensorManager.unregisterListener(this);
    }

    @Override

    // Called by Android with new data: values[0]=x, [1]=y, [2]=z in m/s^2.
    public void onSensorChanged(SensorEvent event) {
        // Divide by Earth's gravity (9.81 m/s^2) to convert each axis to "g".
        float gX = event.values[0] / SensorManager.GRAVITY_EARTH;
        float gY = event.values[1] / SensorManager.GRAVITY_EARTH;
        float gZ = event.values[2] / SensorManager.GRAVITY_EARTH;

        // around 1g when the phone is still
        // Magnitude (length) of the acceleration vector.
        double gForce = Math.sqrt(gX * gX + gY * gY + gZ * gZ);

        // Strong enough to be a shake?
        if (gForce > SHAKE_THRESHOLD_G) {
            long now = System.currentTimeMillis();

            // Ignore if the last shake was less than 1.5 s ago (cooldown).
            if (now - lastShakeTime < SHAKE_COOLDOWN_MS) return;

            lastShakeTime = now;

            // Tell the screen a shake happened -> MapActivity opens the SOS dialog.
            listener.onShake();
        }
    }

    // Required by the interface; we don't need accuracy changes.
    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) { }
}