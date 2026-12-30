package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.home;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.PrayerTimes;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.BaseActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.FigureEightView;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.QiblaArrowView;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.home.QiblaSensor.Compass;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.LocationHelper;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.SunMoon;

/**
 * Qibla: says which way to turn, in words, until the arrow points straight up.
 *
 * When the compass isn't sure of itself, the arrow makes way for "move your phone in an 8" and
 * comes back by itself once the compass is right. Some phones never say so: the arrow can be shown
 * anyway, with a warning. The same page opens from "Looks wrong?" for a phone that is wrong
 * without knowing it.
 */
public final class QiblaActivity extends BaseActivity implements QiblaSensor.Listener {
    private static final float FACING = 5f, STILL_FACING = 8f, LITTLE = 45f, AROUND = 135f;
    /** Turning of the phone, in degrees, that makes about three rounds of an 8. */
    private static final float ENOUGH = 1500f;

    private QiblaSensor sensor;
    private QiblaArrowView arrow;
    private FigureEightView eight;
    private View fixing, tipBox;
    private TextView what, sub, tip, fix;
    private float bearing = Float.NaN;
    private boolean facing;
    private int said;
    private long saidAt;

    @Nullable private Compass compass;                          // null: nothing heard yet
    /** The "8" page is up; {@code asked}: opened by hand; {@code skipped}: closed by hand, don't come back. */
    private boolean calibrating, asked, skipped;
    private float turned;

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
        fix = findViewById(R.id.qibla_fix);
        tipBox = findViewById(R.id.qibla_tip_box);
        fixing = findViewById(R.id.qibla_calibrate);
        eight = findViewById(R.id.qibla_eight);
        tipBox.setOnClickListener(v -> {
            Haptics.tick(this);
            calibrate(true);
        });
        findViewById(R.id.qibla_skip).setOnClickListener(v -> {
            Haptics.tick(this);
            skipped = true;
            arrowAgain();
        });
        sensor = new QiblaSensor(this, this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        calibrating = false;                                    // asked for again below if still needed
        compass = null;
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
        boolean known = here != null;
        bearing = known ? (float) SunMoon.qiblaBearing(here[0], here[1]) : Float.NaN;
        findViewById(R.id.qibla_city).setVisibility(known ? View.GONE : View.VISIBLE);
        layout();
        if (!known) {
            what.setText(R.string.q_need_city);
            sub.setText(R.string.q_need_city_sub);
            return;
        }
        sensor.setLocation(here[0], here[1]);
        said = 0;
        tip(R.string.q_hold, false);
        if (!sensor.available()) {
            int d = Math.round(bearing) % 360;
            String side = getResources().getStringArray(R.array.q_directions)[Math.round(d / 45f) % 8];
            what.setText(R.string.q_no_compass);
            sub.setText(getString(R.string.q_from_north, side, d));
            arrow.setAngle(bearing, false);
        }
    }

    private void layout() {
        boolean known = !Float.isNaN(bearing);
        fixing.setVisibility(calibrating ? View.VISIBLE : View.GONE);
        arrow.setVisibility(calibrating ? View.GONE : known ? View.VISIBLE : View.INVISIBLE);
        tipBox.setVisibility(known && !calibrating && sensor.available() ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onHeading(float degrees) {
        if (Float.isNaN(bearing) || calibrating) return;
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
        sub.setText(!facing ? R.string.q_stop : compass == null || compass == Compass.FINE ? R.string.q_there : R.string.q_unsure);
    }

    // ── Can the compass be trusted? ─────────────────────────────────────────

    @Override
    public void onCompass(@NonNull Compass now) {
        compass = now;
        if (Float.isNaN(bearing)) return;
        said = 0;                                               // "this is the direction" may have to change
        if (now == Compass.CALIBRATE && !calibrating && !skipped) {
            calibrate(false);
            return;
        }
        if (calibrating) {
            if (!asked && now != Compass.CALIBRATE) ready();
            return;
        }
        about();
    }

    @Override
    public void onTurned(float degrees) {
        if (!calibrating) return;
        turned += degrees;
        eight.setDone(turned / ENOUGH);
        // Opened by hand: the compass thought it was right all along, so the movement decides.
        if (turned < ENOUGH) return;
        if (asked && compass != Compass.CALIBRATE) {
            ready();
            return;
        }
        turned = 0;                                             // still not sure: another round
        sub.setText(R.string.q_cal_again);
    }

    private void calibrate(boolean byHand) {
        if (calibrating || Float.isNaN(bearing)) return;
        calibrating = true;
        asked = byHand;
        turned = 0;
        facing = false;
        eight.setDone(0);
        what.setText(R.string.q_cal_title);
        sub.setText(R.string.q_cal_sub);
        layout();
        Motion.appear(fixing);
    }

    private void ready() {
        Haptics.click(this);
        arrowAgain();
        if (compass == Compass.FINE) tip(R.string.q_cal_ready, false);
    }

    private void arrowAgain() {
        calibrating = false;
        said = 0;
        layout();
        about();
        Motion.appear(arrow);
    }

    private void about() {
        if (compass == Compass.CALIBRATE) tip(R.string.q_calibrate, true);
        else if (compass == Compass.MAGNET) tip(R.string.q_magnet, true);
        else tip(R.string.q_hold, false);
    }

    /** {@code warn}: on yellow instead of green. */
    private void tip(int text, boolean warn) {
        tip.setText(text);
        tipBox.setBackgroundTintList(warn ? ColorStateList.valueOf(ContextCompat.getColor(this, R.color.d_notice)) : null);
        int words = ContextCompat.getColor(this, warn ? R.color.d_on_notice : R.color.d_on_teal);
        tip.setTextColor(words);
        fix.setTextColor(warn ? words : ContextCompat.getColor(this, R.color.d_gold));
        ((ImageView) findViewById(R.id.qibla_tip_icon)).setImageTintList(ColorStateList.valueOf(
                ContextCompat.getColor(this, warn ? R.color.d_notice_icon : R.color.d_gold)));
    }
}
