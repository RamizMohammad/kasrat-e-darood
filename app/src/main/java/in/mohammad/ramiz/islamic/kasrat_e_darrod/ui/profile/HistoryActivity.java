package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.profile;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Guest;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.LocalStats;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.cache.Cached;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.cache.Prefetch;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.offline.OfflineStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiClient;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.BaseActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.KHeatmapView;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Numbers;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;

/**
 * My history: the last 7 days with their sum on top, a button to every single count, and 12
 * weeks as dots. The same numbers as on Me; the saved copy works without internet.
 */
public final class HistoryActivity extends BaseActivity implements OfflineStore.Listener {

    private static final int DAYS = 7;

    private SwipeRefreshLayout refresh;
    private boolean guest;                                          // no account: only what is on this phone
    @Nullable private dto.MyStats stats;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history);
        EdgeInsets.padSystemBars(findViewById(R.id.root), false);
        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        findViewById(R.id.hist_every).setOnClickListener(v -> startActivity(SubmissionsActivity.intent(this, null)));
        guest = Guest.on(this);
        findViewById(R.id.hist_every).setVisibility(guest ? View.GONE : View.VISIBLE);
        findViewById(R.id.hist_retry).setOnClickListener(v -> load(true));
        refresh = findViewById(R.id.hist_refresh);
        refresh.setColorSchemeColors(ContextCompat.getColor(this, R.color.d_accent));
        refresh.setProgressBackgroundColorSchemeColor(ContextCompat.getColor(this, R.color.d_fill));
        refresh.setOnRefreshListener(() -> load(true));
        ((TextView) findViewById(R.id.hist_dots_hint)).setText(AppPrefs.isDark(this) ? R.string.h_dots_dark : R.string.h_dots);
        ((KHeatmapView) findViewById(R.id.hist_dots)).setListener((day, total) -> {
            Haptics.tick(this);
            TextView t = findViewById(R.id.hist_dot_day);
            t.setText(getString(R.string.h_day_cd, date(day, "EEEE d MMMM"), Numbers.format(total)));
            t.setVisibility(View.VISIBLE);
        });
        if (savedInstanceState == null) Motion.enterStack(findViewById(R.id.hist_column));
    }

    @Override
    protected void onResume() {
        super.onResume();
        OfflineStore.get(this).addListener(this);
        load(false);                                                // something may have been taken back
    }

    @Override
    protected void onPause() {
        OfflineStore.get(this).removeListener(this);
        super.onPause();
    }

    /** Counts left this phone, or a new one waits. */
    @Override public void onWaiting(@NonNull OfflineStore.Waiting w) { show(); }

    private void load(boolean force) {
        findViewById(R.id.hist_error).setVisibility(View.GONE);
        if (guest) {
            OfflineStore.get(this).logs(logs -> {
                stats = LocalStats.of(logs, null, LocalDate.now(), ZoneId.systemDefault());
                refresh.setRefreshing(false);
                if (!isFinishing()) show();
            });
            return;
        }
        Cached.load(this, this, Prefetch.MY_STATS, dto.MyStats.class, Cached.FRESH_SHORT, force,
                () -> ApiClient.get(this).myStats(), new Cached.Result<dto.MyStats>() {
                    @Override
                    public void onData(@NonNull dto.MyStats data, boolean fromCache) {
                        stats = data;
                        show();
                    }

                    @Override
                    public void onError(boolean hadCache, boolean offline) {
                        if (stats == null) Motion.show(findViewById(R.id.hist_error));
                    }

                    @Override public void onDone() { refresh.setRefreshing(false); }
                });
    }

    private void show() {
        if (stats == null) return;
        Map<LocalDate, Long> totals = new HashMap<>();
        if (stats.days != null) {
            for (dto.DayTotal d : stats.days) {
                try {
                    totals.put(LocalDate.parse(d.date), d.total);
                } catch (RuntimeException ignored) { }
            }
        }
        LocalDate today = LocalDate.now();
        long waiting = guest ? 0 : OfflineStore.get(this).waiting().today(), sum = 0;
        if (waiting > 0) totals.merge(today, waiting, Long::sum);
        TextView note = findViewById(R.id.hist_waiting);
        note.setText(getString(R.string.h_waiting, Numbers.format(waiting)));
        note.setVisibility(waiting > 0 ? View.VISIBLE : View.GONE);

        LinearLayout box = findViewById(R.id.hist_days);
        box.removeAllViews();
        for (int i = 0; i < DAYS; i++) {
            LocalDate day = today.minusDays(i);
            long n = totals.getOrDefault(day, 0L);
            sum += n;
            String weekday = date(day, "EEEE"), number = Numbers.format(n);
            String name = i == 0 ? getString(R.string.subs_today) : i == 1 ? getString(R.string.subs_yesterday) : weekday;
            View v = LayoutInflater.from(this).inflate(R.layout.item_d_day, box, false);
            ((TextView) v.findViewById(R.id.day_name)).setText(name);
            ((TextView) v.findViewById(R.id.day_date)).setText(i < 2 ? weekday : date(day, "d MMMM"));
            ((TextView) v.findViewById(R.id.day_total)).setText(number);
            v.setContentDescription(getString(R.string.h_day_cd, name, number));
            if (guest) v.setClickable(false);
            else v.setOnClickListener(x -> startActivity(SubmissionsActivity.intent(this, day)));
            box.addView(v);
        }
        ((TextView) findViewById(R.id.hist_total)).setText(Numbers.format(sum));
        ((KHeatmapView) findViewById(R.id.hist_dots)).setDays(stats.days);
    }

    @NonNull
    private String date(@NonNull LocalDate day, @NonNull String pattern) {
        return day.format(DateTimeFormatter.ofPattern(pattern, getResources().getConfiguration().getLocales().get(0)));
    }
}
