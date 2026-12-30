package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.home;

import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.PrayerTimes;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.BaseActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.QiblaArrowView;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.LocationHelper;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.SunMoon;

/** Qibla: says which way to turn, in words, until the arrow points straight up. */
public final class QiblaActivity extends BaseActivity implements QiblaSensor.Listener {
    private static final float FACING = 5f, STILL_FACING = 8f, LITTLE = 45f, AROUND = 135f;

    private QiblaSensor sensor;
    private QiblaArrowView arrow;
    private TextView what, sub, tip;
    private float bearing = Float.NaN;
    private boolean facing;
    private int said;
    private long saidAt;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_qibla);
        EdgeInsets.padSystemBars(findViewById(R.id.root), false);
        WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        bars.setAppearanceLightStatusBars(false);               // a dark ground in both themes
        bars.setAppearanceLightNavigationBars(false);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        findViewById(R.id.qibla_city).setOnClickListener(v -> startActivity(CityActivity.intent(this, false)));
        arrow = findViewById(R.id.qibla_arrow);
        what = findViewById(R.id.qibla_do);
        sub = findViewById(R.id.qibla_sub);
        tip = findViewById(R.id.qibla_tip);
        sensor = new QiblaSensor(this, this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        place();
        sensor.start();
    }

    @Override
    protected void onPause() {
        sensor.stop();
        super.onPause();
    }

    /** The fix the phone has now is the best one; else the city used for prayer times. */
    private void place() {
        double[] here = LocationHelper.lastKnown(this);
        PrayerTimes.Place p = PrayerTimes.place(this);
        if (here == null && p != null) here = new double[]{p.lat, p.lon};
        boolean known = here != null, compass = sensor.available();
        findViewById(R.id.qibla_city).setVisibility(known ? View.GONE : View.VISIBLE);
        findViewById(R.id.qibla_tip_box).setVisibility(known && compass ? View.VISIBLE : View.GONE);
        arrow.setVisibility(known ? View.VISIBLE : View.INVISIBLE);
        if (here == null) {
            bearing = Float.NaN;
            what.setText(R.string.q_need_city);
            sub.setText(R.string.q_need_city_sub);
            return;
        }
        bearing = (float) SunMoon.qiblaBearing(here[0], here[1]);
        sensor.setLocation(here[0], here[1]);
        said = 0;
        if (!compass) {
            int d = Math.round(bearing) % 360;
            String side = getResources().getStringArray(R.array.q_directions)[Math.round(d / 45f) % 8];
            what.setText(R.string.q_no_compass);
            sub.setText(getString(R.string.q_from_north, side, d));
            arrow.setAngle(bearing, false);
        }
    }

    @Override
    public void onHeading(float degrees) {
        if (Float.isNaN(bearing)) return;
        float turn = QiblaArrowView.turn(degrees, bearing);
        boolean now = Math.abs(turn) <= (facing ? STILL_FACING : FACING);
        if (now && !facing) Haptics.click(this);               // felt without looking
        arrow.setAngle(turn, now);
        long t = SystemClock.uptimeMillis();
        boolean change = now != facing;
        facing = now;
        if (!change && t - saidAt < 500) return;                // words that flicker can't be read
        float a = Math.abs(turn);
        int say = facing ? R.string.q_facing : a > AROUND ? R.string.q_around
                : turn > 0 ? (a <= LITTLE ? R.string.q_little_right : R.string.q_right)
                : (a <= LITTLE ? R.string.q_little_left : R.string.q_left);
        if (say == said) return;
        said = say;
        saidAt = t;
        what.setText(say);
        sub.setText(facing ? R.string.q_there : R.string.q_stop);
    }

    @Override
    public void onAccuracy(boolean unreliable) {
        tip.setText(unreliable ? R.string.q_calibrate : R.string.q_hold);
    }
}
