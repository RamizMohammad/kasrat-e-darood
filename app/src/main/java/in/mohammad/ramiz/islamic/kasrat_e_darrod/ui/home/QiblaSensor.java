package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.home;

import android.content.Context;
import android.hardware.GeomagneticField;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.SystemClock;
import android.view.Surface;
import android.view.WindowManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Where the phone is pointing, in degrees from TRUE north, smoothed, and whether that can be
 * trusted. Uses the rotation-vector sensor (gyro + magnetometer + accelerometer fused) and corrects
 * magnetic → true north with the local declination. The magnetometer itself is read too: it says
 * when it needs calibrating, and a field much weaker or stronger than the earth's here means metal
 * or a magnet close by. Started and stopped with the screen, because the sensors cost battery.
 */
final class QiblaSensor implements SensorEventListener {

    enum Compass { FINE, CALIBRATE, MAGNET }

    interface Listener {
        void onHeading(float degrees);

        /** Called when it changes, and once after starting. */
        void onCompass(@NonNull Compass now);

        /** The phone was turned by this much, any way round. */
        void onTurned(float degrees);
    }

    /** A bad reading has to last this long before anyone is bothered with it; a good one a little less. */
    private static final long BAD_MS = 1200, GOOD_MS = 700;
    /** How far from the expected strength is still the earth's own field. */
    private static final float WEAK = 0.55f, STRONG = 1.6f;
    private static final float ANYWHERE_LEAST = 25f, ANYWHERE_MOST = 65f;      // µT, over the whole earth

    private final SensorManager manager;
    private final WindowManager window;
    private final Listener listener;
    @Nullable private final Sensor magnet;
    private final float[] rotation = new float[9], remapped = new float[9], orientation = new float[3];
    private final float[] before = new float[9], change = new float[3];
    private boolean hasBefore;
    private float declination;
    private float smoothed = Float.NaN;

    private float least = ANYWHERE_LEAST * WEAK, most = ANYWHERE_MOST * STRONG, strength = Float.NaN;
    private int accuracy = SensorManager.SENSOR_STATUS_ACCURACY_HIGH;
    @Nullable private Compass said, seen;
    private long seenSince;

    QiblaSensor(@NonNull Context ctx, @NonNull Listener listener) {
        manager = (SensorManager) ctx.getSystemService(Context.SENSOR_SERVICE);
        window = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
        magnet = manager == null ? null : manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        this.listener = listener;
    }

    /** False when the phone has no compass (then the dial stays north-up). */
    boolean available() {
        return manager != null && manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null;
    }

    void setLocation(double lat, double lng) {
        GeomagneticField f = new GeomagneticField((float) lat, (float) lng, 0f, System.currentTimeMillis());
        declination = f.getDeclination();
        float here = f.getFieldStrength() / 1000f;                          // nT → µT
        least = here * WEAK;
        most = here * STRONG;
    }

    void start() {
        if (!available()) return;
        said = seen = null;
        hasBefore = false;
        strength = Float.NaN;
        manager.registerListener(this, manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR), SensorManager.SENSOR_DELAY_UI);
        if (magnet != null) manager.registerListener(this, magnet, SensorManager.SENSOR_DELAY_UI);
    }

    void stop() {
        if (manager != null) manager.unregisterListener(this);
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        if (e.sensor.getType() == Sensor.TYPE_MAGNETIC_FIELD) {
            float x = e.values[0], y = e.values[1], z = e.values[2];
            float now = (float) Math.sqrt(x * x + y * y + z * z);
            strength = Float.isNaN(strength) ? now : strength + (now - strength) * 0.15f;
            if (e.accuracy >= SensorManager.SENSOR_STATUS_UNRELIABLE) accuracy = e.accuracy;
            check();
            return;
        }
        SensorManager.getRotationMatrixFromVector(rotation, e.values);
        turned();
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
        if (magnet == null) check();
    }

    /** Adds up movement; a hand holding still trembles by less than a degree. */
    private void turned() {
        if (hasBefore) {
            SensorManager.getAngleChange(change, rotation, before);
            float d = (float) Math.toDegrees(Math.sqrt(change[0] * change[0] + change[1] * change[1] + change[2] * change[2]));
            if (d < 1f) return;                                             // measured from the same place next time
            if (d < 90f) listener.onTurned(d);                              // more is a jump of the sensor
        }
        System.arraycopy(rotation, 0, before, 0, before.length);
        hasBefore = true;
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int to) {
        // The rotation vector often says nothing, or "high" whatever happens: the magnetometer goes first.
        if (magnet != null && sensor.getType() != Sensor.TYPE_MAGNETIC_FIELD) return;
        if (to >= SensorManager.SENSOR_STATUS_UNRELIABLE) accuracy = to;
        check();
    }

    @NonNull
    static Compass judge(int accuracy, float strength, float least, float most) {
        if (accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW) return Compass.CALIBRATE;
        if (!Float.isNaN(strength) && (strength < least || strength > most)) return Compass.MAGNET;
        return Compass.FINE;
    }

    private void check() {
        Compass now = judge(accuracy, strength, least, most);
        long t = SystemClock.elapsedRealtime();
        if (now != seen) {
            seen = now;
            seenSince = t;
        }
        if (now == said || t - seenSince < (now == Compass.FINE ? GOOD_MS : BAD_MS)) return;
        said = now;
        listener.onCompass(now);
    }
}
