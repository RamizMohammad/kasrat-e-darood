package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.home;

import android.content.Context;
import android.hardware.GeomagneticField;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.view.Surface;
import android.view.WindowManager;

import androidx.annotation.NonNull;

/**
 * Where the phone is pointing, in degrees from TRUE north, smoothed.
 * Uses the rotation-vector sensor (gyro + magnetometer + accelerometer fused)
 * and corrects magnetic → true north with the local declination. Start in
 * onStart, stop in onStop: the sensor costs battery only while Home is visible.
 */
final class QiblaSensor implements SensorEventListener {

    interface Listener {
        void onHeading(float degrees);

        /** The magnetometer needs calibrating (move the phone in a figure 8). */
        void onAccuracy(boolean unreliable);
    }

    private final SensorManager manager;
    private final WindowManager window;
    private final Listener listener;
    private final float[] rotation = new float[9], remapped = new float[9], orientation = new float[3];
    private float declination;
    private float smoothed = Float.NaN;

    QiblaSensor(@NonNull Context ctx, @NonNull Listener listener) {
        manager = (SensorManager) ctx.getSystemService(Context.SENSOR_SERVICE);
        window = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
        this.listener = listener;
    }

    /** False when the phone has no compass (then the dial stays north-up). */
    boolean available() {
        return manager != null && manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null;
    }

    void setLocation(double lat, double lng) {
        declination = new GeomagneticField((float) lat, (float) lng, 0f, System.currentTimeMillis()).getDeclination();
    }

    void start() {
        if (!available()) return;
        manager.registerListener(this, manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR),
                SensorManager.SENSOR_DELAY_UI);
    }

    void stop() {
        if (manager != null) manager.unregisterListener(this);
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        SensorManager.getRotationMatrixFromVector(rotation, e.values);
        // Keep "where the top of the screen points" right in landscape too.
        int axisX = SensorManager.AXIS_X, axisY = SensorManager.AXIS_Y;
        int rot = window != null && window.getDefaultDisplay() != null ? window.getDefaultDisplay().getRotation()
                : Surface.ROTATION_0;
        switch (rot) {
            case Surface.ROTATION_90: axisX = SensorManager.AXIS_Y; axisY = SensorManager.AXIS_MINUS_X; break;
            case Surface.ROTATION_180: axisX = SensorManager.AXIS_MINUS_X; axisY = SensorManager.AXIS_MINUS_Y; break;
            case Surface.ROTATION_270: axisX = SensorManager.AXIS_MINUS_Y; axisY = SensorManager.AXIS_X; break;
            default: break;
        }
        SensorManager.remapCoordinateSystem(rotation, axisX, axisY, remapped);
        SensorManager.getOrientation(remapped, orientation);
        float heading = ((float) Math.toDegrees(orientation[0]) + declination + 360f) % 360f;
        if (Float.isNaN(smoothed)) {
            smoothed = heading;
        } else {
            // Low-pass along the shortest way round (no spin at the 359° → 0° wrap).
            float d = (heading - smoothed + 540f) % 360f - 180f;
            smoothed = (smoothed + d * 0.18f + 360f) % 360f;
        }
        listener.onHeading(smoothed);
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        listener.onAccuracy(accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE
                || accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW);
    }
}
