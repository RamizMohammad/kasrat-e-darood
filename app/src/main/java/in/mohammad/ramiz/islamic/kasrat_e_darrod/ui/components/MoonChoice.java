package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components;

import android.content.Context;
import android.view.View;

import androidx.annotation.NonNull;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.PrefsSync;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.reminders.Reminders;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Dates;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.widget.TodayWidget;

/** "A day earlier / Same day / A day later" (view_moon): moves every Hijri date in the app, reminders included. */
public final class MoonChoice {
    private static final int[] IDS = {R.id.moon_earlier, R.id.moon_same, R.id.moon_later};
    /** Seen a day later here: today is still the day before. */
    private static final int[] DAYS = {1, 0, -1};

    private MoonChoice() { }

    public static void bind(@NonNull View box, @NonNull Runnable changed) {
        for (int i = 0; i < IDS.length; i++) {
            int days = DAYS[i];
            boolean on = Dates.hijriOffset() == days;
            View b = box.findViewById(IDS[i]);
            b.setBackgroundResource(on ? R.drawable.bg_d_soft_16_on : R.drawable.bg_d_soft_16);
            b.setSelected(on);
            b.setOnClickListener(v -> {
                if (Dates.hijriOffset() == days) return;
                set(v.getContext(), days);
                bind(box, changed);
                changed.run();
            });
        }
    }

    public static void set(@NonNull Context ctx, int days) {
        Context app = ctx.getApplicationContext();
        Haptics.click(app);
        Dates.setHijriOffset(app, days);
        PrefsSync.changed(app);
        Reminders.sync(app);
        TodayWidget.refresh(app);
    }
}
