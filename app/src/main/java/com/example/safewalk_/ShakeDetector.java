package com.example.safewalk_;

import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;

public class ShakeDetector implements SensorEventListener {

    private static final float SHAKE_THRESHOLD_GRAVITY = 1.9F;
    private static final int SHAKE_SLOP_TIME_MS = 250;
    private static final int SHAKE_COUNT_RESET_TIME_MS = 1500;
    private static final int REQUIRED_SHAKE_COUNT = 3;

    private OnShakeListener listener;
    private long lastShakeTimestamp;
    private int shakeCount;

    public interface OnShakeListener {
        void onShake();
    }

    public ShakeDetector(OnShakeListener listener) {
        this.listener = listener;
    }

    public void setOnShakeListener(OnShakeListener listener) {
        this.listener = listener;
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        // No accuracy handling needed for emergency shake detection.
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (listener == null || event == null || event.values.length < 3) return;

        float gX = event.values[0] / SensorManager.GRAVITY_EARTH;
        float gY = event.values[1] / SensorManager.GRAVITY_EARTH;
        float gZ = event.values[2] / SensorManager.GRAVITY_EARTH;

        float gForce = (float) Math.sqrt(gX * gX + gY * gY + gZ * gZ);
        if (gForce <= SHAKE_THRESHOLD_GRAVITY) return;

        long now = System.currentTimeMillis();
        if (lastShakeTimestamp + SHAKE_SLOP_TIME_MS > now) return;

        if (lastShakeTimestamp + SHAKE_COUNT_RESET_TIME_MS < now) {
            shakeCount = 0;
        }

        lastShakeTimestamp = now;
        shakeCount++;

        if (shakeCount >= REQUIRED_SHAKE_COUNT) {
            shakeCount = 0;
            listener.onShake();
        }
    }
}
