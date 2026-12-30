package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.home;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.snackbar.Snackbar;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.DuaNow;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.TimeDuas;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.monitor.Monitor;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.BaseActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Fx;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Numbers;

/**
 * The duas for this time of day, one at a time and large: "I have recited it" brings the next one,
 * and after the last it says that this is all for now. Opens from Home's card (data/DuaNow keeps
 * both the same).
 */
public final class DuaActivity extends BaseActivity {

    private static final String AT = "at", REREAD = "reread", WHEN = "when";

    private DuaNow now;
    private int at;                          // the dua on the page; -1: "Done for now"
    private boolean reread;                  // all were done, and they are being read once more

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_dua);
        EdgeInsets.padSystemBars(findViewById(R.id.root), false);
        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        findViewById(R.id.dua_home).setOnClickListener(v -> finish());
        findViewById(R.id.dua_recited).setOnClickListener(v -> recited());
        findViewById(R.id.dua_previous).setOnClickListener(v -> go(at - 1));
        findViewById(R.id.dua_following).setOnClickListener(v -> go(at + 1));
        findViewById(R.id.dua_copy).setOnClickListener(v -> copy());
        findViewById(R.id.dua_again).setOnClickListener(v -> {
            Haptics.tick(this);
            reread = true;
            at = 0;
            show(-1);
        });
        now = DuaNow.get(this);
        at = now.next(0);
        if (savedInstanceState != null && now.when.equals(savedInstanceState.getString(WHEN))) {
            at = savedInstanceState.getInt(AT);
            reread = savedInstanceState.getBoolean(REREAD);
        }
        show(0);
        if (savedInstanceState == null) Motion.enterStack(findViewById(at < 0 ? R.id.dua_done : R.id.dua_column));
    }

    /** Left open until the evening: the evening's duas. */
    @Override
    protected void onRestart() {
        super.onRestart();
        DuaNow fresh = DuaNow.get(this);
        if (fresh.when.equals(now.when)) return;
        now = fresh;
        reread = false;
        at = now.next(0);
        show(0);
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt(AT, at);
        out.putBoolean(REREAD, reread);
        out.putString(WHEN, now.when);
    }

    private void recited() {
        if (at < 0) return;
        Haptics.click(this);
        now.recite(now.duas.get(at));
        at = reread ? (at + 1 < now.duas.size() ? at + 1 : -1) : now.next(at);
        if (at < 0) {
            reread = false;
            Monitor.event(Monitor.DUAS_DONE);
        }
        show(1);
    }

    private void go(int to) {
        if (to < 0 || to >= now.duas.size()) return;
        Haptics.tick(this);
        int way = to > at ? 1 : -1;
        at = to;
        show(way);
    }

    /** {@code way}: 1 the next one comes in, -1 the one before, 0 without moving. */
    private void show(int way) {
        boolean done = at < 0;
        View page = findViewById(R.id.dua_scroll), end = findViewById(R.id.dua_done);
        page.setVisibility(done ? View.GONE : View.VISIBLE);
        findViewById(R.id.dua_footer).setVisibility(done ? View.GONE : View.VISIBLE);
        end.setVisibility(done ? View.VISIBLE : View.GONE);
        findViewById(R.id.dua_done_footer).setVisibility(done ? View.VISIBLE : View.GONE);
        if (done) {
            text(R.id.dua_done_sub, getString(R.string.du_done_sub, getString(now.slot.next().label)));
            if (way != 0) {
                Motion.swap(end);
                Fx.pop(findViewById(R.id.dua_done_tick));
            }
            return;
        }
        TimeDuas.Dua d = now.duas.get(at);
        int all = now.duas.size();
        text(R.id.dua_place, getString(R.string.du_place, getString(now.slot.label), Numbers.format(at + 1), Numbers.format(all)));
        steps(all);
        text(R.id.dua_title, getString(d.title));
        text(R.id.dua_arabic, d.arabic);
        text(R.id.dua_translit, d.transliteration);
        text(R.id.dua_meaning, getString(d.meaning));
        text(R.id.dua_ref, d.reference);
        findViewById(R.id.dua_previous).setVisibility(at > 0 ? View.VISIBLE : View.INVISIBLE);
        findViewById(R.id.dua_following).setVisibility(at < all - 1 ? View.VISIBLE : View.INVISIBLE);
        if (way == 0) return;
        ((NestedScrollView) page).scrollTo(0, 0);
        Motion.slideIn(findViewById(R.id.dua_column), way);
    }

    /** A line per dua: green when recited, dark for the one on the page. */
    private void steps(int all) {
        LinearLayout row = findViewById(R.id.dua_steps);
        float dp = getResources().getDisplayMetrics().density;
        while (row.getChildCount() < all) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            if (row.getChildCount() > 0) lp.leftMargin = Math.round(6 * dp);
            View v = new View(this);
            v.setBackgroundResource(R.drawable.bg_d_step);
            row.addView(v, lp);
        }
        while (row.getChildCount() > all) row.removeViewAt(all);
        for (int i = 0; i < all; i++) {
            View v = row.getChildAt(i);
            v.setSelected(now.recited(now.duas.get(i)));
            v.setActivated(i == at);
        }
    }

    private void copy() {
        if (at < 0) return;
        TimeDuas.Dua d = now.duas.get(at);
        ClipboardManager cm = getSystemService(ClipboardManager.class);
        if (cm == null) return;
        cm.setPrimaryClip(ClipData.newPlainText(getString(d.title), d.arabic + "\n" + d.transliteration + "\n"
                + getString(d.meaning) + "\n— " + d.reference));
        Haptics.tick(this);
        Snackbar.make(findViewById(R.id.root), R.string.home_dua_copied, Snackbar.LENGTH_SHORT)
                .setAnchorView(R.id.dua_footer).show();
    }

    private void text(int id, @NonNull CharSequence words) { ((TextView) findViewById(id)).setText(words); }
}
