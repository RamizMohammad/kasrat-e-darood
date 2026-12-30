package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.entry;

import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.NumberPicker;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.time.LocalDate;
import java.time.Month;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.TextStyle;
import java.util.Locale;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.PrayerTimes;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.TokenStore;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiClient;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiErrors;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.BaseActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.KasratDialog;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.SegmentRow;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.home.CityActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.nav.Nav;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.profile.SignOut;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.LeaveGuard;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.SimpleTextWatcher;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * "About you": name, date of birth, gender, a phone number if they like, and their city for the
 * prayer times. Asked once after a new account is made (the server says who still has to answer),
 * and opened again from Settings as "My details" to correct something.
 *
 * Everything but the city (it stays on the phone) goes to the account, where only its owner sees
 * it. Accounts are for people of 13 or older: a younger child's new account is deleted at once,
 * and the app goes on without one.
 */
public final class DetailsActivity extends BaseActivity {

    private static final String EDIT = "edit";
    private static final String[] GENDERS = {"male", "female", "unsaid"};
    private static final int MIN_AGE = 13, MAX_AGE = 120, LONGEST_NAME = 80;
    private static final String PHONE = "\\+?[0-9]{7,15}";
    /** "Later", when saving didn't work: asked again the next time the app starts. */
    private static boolean later;

    /** Settings' "My details". */
    @NonNull
    public static Intent edit(@NonNull Context ctx) {
        return new Intent(ctx, DetailsActivity.class).putExtra(EDIT, true);
    }

    /** For ui/base/Router. */
    public static boolean needed(@NonNull Context ctx) {
        TokenStore store = new TokenStore(ctx);
        return !later && store.isLoggedIn() && store.needsDetails();
    }

    /** Someone signed in: "Later" was said by whoever was there before. */
    public static void askAgain() { later = false; }

    private boolean edit, busy, changed;
    private EditText name, phone;
    private TextView born, error, city;
    private SegmentRow gender;
    private MaterialButton save;
    @Nullable private LocalDate birth;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        edit = getIntent().getBooleanExtra(EDIT, false);
        setContentView(R.layout.activity_details);
        EdgeInsets.padSystemBars(findViewById(R.id.root), true);
        name = findViewById(R.id.details_name);
        phone = findViewById(R.id.details_phone);
        born = findViewById(R.id.details_born);
        error = findViewById(R.id.details_error);
        city = findViewById(R.id.details_city);
        gender = findViewById(R.id.details_gender);
        save = findViewById(R.id.details_save);

        gender.set(new CharSequence[]{getString(R.string.dt_male), getString(R.string.dt_female), getString(R.string.dt_unsaid)}, i -> {
            gender.pick(i);
            changed = true;
            error.setVisibility(View.GONE);
        });
        gender.pick(-1);
        born.setOnClickListener(v -> {
            Haptics.tick(this);
            pickBirth();
        });
        city.setOnClickListener(v -> {
            Haptics.tick(this);
            startActivity(CityActivity.intent(this, false));
        });
        save.setOnClickListener(v -> attempt());
        findViewById(R.id.details_later).setOnClickListener(v -> {
            later = true;
            go();
        });

        View back = findViewById(R.id.btn_back);
        if (edit) {
            LeaveGuard.on(this, back, () -> busy || changed);
            ((TextView) findViewById(R.id.details_title)).setText(R.string.dt_mine);
            findViewById(R.id.details_city_box).setVisibility(View.GONE);         // it has its own line in Settings
            save.setText(R.string.action_save);
        } else {
            back.setVisibility(View.GONE);
        }

        if (savedInstanceState != null) {                         // the fields restore themselves
            gender.pick(savedInstanceState.getInt("gender", -1));
            birth = read(savedInstanceState.getString("birth"));
            changed = savedInstanceState.getBoolean("changed");
            showBirth();
        } else {
            name.setText(known(new TokenStore(this).userName()));
            if (edit) load();
            Motion.enterStack(findViewById(R.id.details_column));
        }
        // After the first text is in: only what the person types counts as a change.
        name.post(() -> {
            SimpleTextWatcher typed = new SimpleTextWatcher(t -> {
                changed = true;
                error.setVisibility(View.GONE);
            });
            name.addTextChangedListener(typed);
            phone.addTextChangedListener(typed);
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        PrayerTimes.Place p = PrayerTimes.place(this);
        city.setText(p == null ? getString(R.string.dt_city_choose) : p.name == null ? getString(R.string.st_city_here) : p.name);
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("gender", gender.picked());
        out.putString("birth", birth == null ? null : birth.toString());
        out.putBoolean("changed", changed);
    }

    /** Google sometimes gives no name; the server then calls the person "User". */
    @NonNull
    private static String known(@Nullable String name) { return name == null || name.equals("User") ? "" : name; }

    @Nullable
    private static LocalDate read(@Nullable String iso) {
        try {
            return iso == null ? null : LocalDate.parse(iso);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** What the account has now. */
    private void load() {
        setBusy(true);
        ApiClient.get(this).me().enqueue(new Callback<dto.UserDto>() {
            @Override
            public void onResponse(@NonNull Call<dto.UserDto> c, @NonNull Response<dto.UserDto> r) {
                if (isFinishing() || isDestroyed()) return;
                dto.UserDto u = r.body();
                if (!r.isSuccessful() || u == null) {
                    unreachable();
                    return;
                }
                setBusy(false);
                name.setText(known(u.displayName));
                phone.setText(u.phone == null ? "" : u.phone);
                birth = read(u.birthDate);
                showBirth();
                for (int i = 0; i < GENDERS.length; i++) if (GENDERS[i].equals(u.gender)) gender.pick(i);
                name.post(() -> changed = false);
            }

            @Override
            public void onFailure(@NonNull Call<dto.UserDto> c, @NonNull Throwable t) {
                if (!isFinishing() && !isDestroyed()) unreachable();
            }

            private void unreachable() {
                Toast.makeText(getApplicationContext(), R.string.err_network, Toast.LENGTH_LONG).show();
                finish();
            }
        });
    }

    // ── Date of birth ───────────────────────────────────────────────────────

    private void showBirth() {
        born.setText(birth == null ? getString(R.string.dt_born_choose) : say(birth));
    }

    @NonNull
    private String say(@NonNull LocalDate d) {
        Locale l = getResources().getConfiguration().getLocales().get(0);
        return d.format(DateTimeFormatter.ofPattern("d MMMM yyyy", l));
    }

    /** Three wheels, with the month as a word: day and month can't be mixed up. */
    private void pickBirth() {
        View v = LayoutInflater.from(this).inflate(R.layout.dialog_birth, null, false);
        NumberPicker day = v.findViewById(R.id.birth_day), month = v.findViewById(R.id.birth_month), year = v.findViewById(R.id.birth_year);
        LocalDate at = birth != null ? birth : LocalDate.of(1980, 1, 1), today = LocalDate.now();
        Locale l = getResources().getConfiguration().getLocales().get(0);
        String[] months = new String[12];
        for (int i = 0; i < 12; i++) months[i] = Month.of(i + 1).getDisplayName(TextStyle.SHORT_STANDALONE, l);
        for (NumberPicker p : new NumberPicker[]{day, month, year}) {
            p.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 20, getResources().getDisplayMetrics()));
        }
        year.setMinValue(today.getYear() - MAX_AGE);
        year.setMaxValue(today.getYear());
        year.setWrapSelectorWheel(false);
        year.setFormatter(String::valueOf);
        month.setMinValue(1);
        month.setMaxValue(12);
        month.setDisplayedValues(months);
        day.setMinValue(1);
        day.setMaxValue(at.lengthOfMonth());
        year.setValue(at.getYear());
        month.setValue(at.getMonthValue());
        day.setValue(at.getDayOfMonth());
        NumberPicker.OnValueChangeListener fit = (p, was, now) ->
                day.setMaxValue(YearMonth.of(year.getValue(), month.getValue()).lengthOfMonth());
        month.setOnValueChangedListener(fit);
        year.setOnValueChangedListener(fit);
        androidx.appcompat.app.AlertDialog d = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dt_born).setView(v)
                .setPositiveButton(R.string.d_ok, null)
                .setNegativeButton(R.string.action_cancel, null).create();
        d.setOnShowListener(x -> d.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(b -> {
            v.clearFocus();                                       // takes in a number that is still being typed
            int last = YearMonth.of(year.getValue(), month.getValue()).lengthOfMonth();
            birth = LocalDate.of(year.getValue(), month.getValue(), Math.min(day.getValue(), last));
            changed = true;
            error.setVisibility(View.GONE);
            showBirth();
            d.dismiss();
        }));
        d.show();
    }

    // ── Saving ──────────────────────────────────────────────────────────────

    private void attempt() {
        if (busy) return;
        String called = String.valueOf(name.getText()).trim().replaceAll("\\s+", " ");
        String number = String.valueOf(phone.getText()).replaceAll("[\\s().-]", "");
        LocalDate today = LocalDate.now();
        if (called.isEmpty() || called.length() > LONGEST_NAME) {
            wrong(R.string.m_name_bad, name);
        } else if (birth == null) {
            wrong(R.string.dt_err_born, born);
        } else if (birth.isAfter(today) || birth.isBefore(today.minusYears(MAX_AGE))) {
            wrong(R.string.dt_err_born_wrong, born);
        } else if (birth.plusYears(MIN_AGE).isAfter(today)) {
            tooYoung(birth);
        } else if (gender.picked() < 0) {
            wrong(R.string.dt_err_gender, gender);
        } else if (!number.isEmpty() && !number.matches(PHONE)) {
            wrong(R.string.dt_err_phone, phone);
        } else {
            send(called, birth, GENDERS[gender.picked()], number);
        }
    }

    private void wrong(@StringRes int message, @NonNull View field) {
        error.setText(message);
        error.setVisibility(View.VISIBLE);
        Haptics.reject(this);
        NestedScrollView scroll = findViewById(R.id.details_scroll);
        scroll.smoothScrollTo(0, Math.max(0, field.getTop() - Math.round(56 * getResources().getDisplayMetrics().density)));
        Motion.nudge(field);
        if (field instanceof EditText) field.requestFocus();
    }

    private void send(@NonNull String called, @NonNull LocalDate birth, @NonNull String who, @NonNull String number) {
        setBusy(true);
        error.setVisibility(View.GONE);
        dto.DetailsRequest body = new dto.DetailsRequest();
        body.displayName = called;
        body.birthDate = birth.toString();
        body.gender = who;
        body.phone = number.isEmpty() ? null : number;
        ApiClient.get(this).saveDetails(body).enqueue(new Callback<dto.UserDto>() {
            @Override
            public void onResponse(@NonNull Call<dto.UserDto> c, @NonNull Response<dto.UserDto> r) {
                if (r.isSuccessful()) {
                    TokenStore store = new TokenStore(DetailsActivity.this);
                    store.setUserName(called);
                    store.setDetails(false, who);
                }
                if (isFinishing() || isDestroyed()) return;
                setBusy(false);
                if (r.isSuccessful()) {
                    Haptics.click(DetailsActivity.this);
                    if (edit) {
                        Toast.makeText(getApplicationContext(), R.string.dt_saved, Toast.LENGTH_SHORT).show();
                        finish();
                    } else go();
                    return;
                }
                ApiErrors.Failure f = ApiErrors.of(r);
                if ("too_young".equals(f.code)) tooYoung(birth);         // this phone's date is wrong
                else if ("bad_birth_date".equals(f.code)) wrong(R.string.dt_err_born_wrong, born);
                else failed(f.status == 422 ? R.string.m_name_bad : R.string.err_generic);
            }

            @Override
            public void onFailure(@NonNull Call<dto.UserDto> c, @NonNull Throwable t) {
                if (isFinishing() || isDestroyed()) return;
                setBusy(false);
                failed(R.string.err_network);
            }
        });
    }

    /** Not the person's fault: they can go on and are asked another time. */
    private void failed(@StringRes int message) {
        error.setText(message);
        error.setVisibility(View.VISIBLE);
        Haptics.reject(this);
        if (!edit) findViewById(R.id.details_later).setVisibility(View.VISIBLE);
    }

    private void go() {
        Nav.next(this);
        finish();
    }

    private void setBusy(boolean on) {
        busy = on;
        save.setEnabled(!on);
        findViewById(R.id.details_progress).setVisibility(on ? View.VISIBLE : View.INVISIBLE);
    }

    // ── Children ────────────────────────────────────────────────────────────

    /** The date is said once more first: a wrong turn of a wheel must not cost anyone their account. */
    private void tooYoung(@NonNull LocalDate birth) {
        KasratDialog ask = KasratDialog.with(this).icon(R.drawable.ic_d_user)
                .title(getString(R.string.dt_young_title, say(birth)))
                .body(edit ? R.string.dt_young_edit : R.string.dt_young_body)
                .primary(R.string.dt_young_change, d -> {
                    d.dismiss();
                    pickBirth();
                });
        if (edit) ask.secondary(R.string.cancel, null).show();
        else ask.secondary(R.string.dt_young_yes, this::leaveAsChild).show();
    }

    private void leaveAsChild() {
        setBusy(true);
        ApiClient.get(this).tooYoung().enqueue(new Callback<dto.OkResponse>() {
            @Override
            public void onResponse(@NonNull Call<dto.OkResponse> c, @NonNull Response<dto.OkResponse> r) {
                if (isFinishing() || isDestroyed()) return;
                setBusy(false);
                if (r.isSuccessful()) SignOut.withoutAccount(DetailsActivity.this);
                else wrong(R.string.err_generic, born);
            }

            @Override
            public void onFailure(@NonNull Call<dto.OkResponse> c, @NonNull Throwable t) {
                if (isFinishing() || isDestroyed()) return;
                setBusy(false);
                wrong(R.string.err_network, born);
            }
        });
    }
}
