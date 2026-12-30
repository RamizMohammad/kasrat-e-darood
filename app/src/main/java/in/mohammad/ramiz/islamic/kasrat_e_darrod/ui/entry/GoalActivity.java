package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.entry;

import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.google.gson.JsonObject;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Guest;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiClient;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.reminders.Reminders;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.BaseActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.SettingRows;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.nav.Nav;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Numbers;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.widget.TodayWidget;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** The last step the first time: how many a day, and which reminders. */
public final class GoalActivity extends BaseActivity {

    private static final int[] GOALS = {100, 300, 500, 1000};
    private static final int[] MINUTES = {5, 15, 25, 50};
    private static final int[] BOXES = {R.id.goal_0, R.id.goal_1, R.id.goal_2, R.id.goal_3};
    private static final int[] NUMBERS = {R.id.goal_0_n, R.id.goal_1_n, R.id.goal_2_n, R.id.goal_3_n};
    private static final int[] TIMES = {R.id.goal_0_t, R.id.goal_1_t, R.id.goal_2_t, R.id.goal_3_t};

    private int picked;
    private boolean daily = true, friday = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_goal);
        EdgeInsets.padSystemBars(findViewById(R.id.root), false);
        AppPrefs prefs = new AppPrefs(this);
        if (savedInstanceState != null) {
            picked = savedInstanceState.getInt("picked");
            daily = savedInstanceState.getBoolean("daily");
            friday = savedInstanceState.getBoolean("friday");
        }
        for (int i = 0; i < GOALS.length; i++) {
            int index = i;
            ((TextView) findViewById(NUMBERS[i])).setText(Numbers.format(GOALS[i]));
            ((TextView) findViewById(TIMES[i])).setText(getString(R.string.go_minutes, MINUTES[i]));
            findViewById(BOXES[i]).setOnClickListener(v -> {
                Haptics.tick(this);
                pick(index);
            });
        }
        pick(picked);
        LinearLayout box = findViewById(R.id.goal_reminders);
        String at;
        try {
            at = LocalTime.parse(prefs.reminderTime()).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT));
        } catch (RuntimeException e) {
            at = prefs.reminderTime();
        }
        SettingRows.toggle(box, getString(R.string.st_every_day, at), null, daily, on -> daily = on);
        SettingRows.toggle(box, getString(R.string.st_friday), getString(R.string.go_friday_sub), friday, on -> friday = on);
        findViewById(R.id.goal_start).setOnClickListener(v -> start(prefs));
        if (savedInstanceState == null) Motion.enterStack(findViewById(R.id.goal_column));
    }

    private void pick(int index) {
        picked = index;
        for (int i = 0; i < BOXES.length; i++) findViewById(BOXES[i]).setSelected(i == index);
        ((TextView) findViewById(R.id.goal_start)).setText(getString(R.string.go_start, Numbers.format(GOALS[index])));
    }

    private void start(@NonNull AppPrefs prefs) {
        Haptics.click(this);
        prefs.setDailyIntention(GOALS[picked]);
        prefs.setFridayReminder(friday);
        // On this phone at once; the account keeps the daily one for the next phone.
        dto.Preferences p = new dto.Preferences();
        p.reminders.enabled = daily;
        p.reminders.time = prefs.reminderTime();
        p.notify = null;
        prefs.saveServerPrefs(p);
        JsonObject reminder = new JsonObject(), inner = new JsonObject(), body = new JsonObject();
        reminder.addProperty("enabled", daily);
        reminder.addProperty("time", p.reminders.time);
        inner.add("reminders", reminder);
        body.add("preferences", inner);
        if (!Guest.on(this)) ApiClient.get(getApplicationContext()).updatePreferences(body).enqueue(new Callback<dto.UserDto>() {
            @Override public void onResponse(@NonNull Call<dto.UserDto> c, @NonNull Response<dto.UserDto> r) { }
            @Override public void onFailure(@NonNull Call<dto.UserDto> c, @NonNull Throwable t) { }
        });
        Reminders.sync(this);
        TodayWidget.refresh(this);
        prefs.markOnboardingDone();
        Nav.next(this);
        finish();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("picked", picked);
        out.putBoolean("daily", daily);
        out.putBoolean("friday", friday);
    }
}
