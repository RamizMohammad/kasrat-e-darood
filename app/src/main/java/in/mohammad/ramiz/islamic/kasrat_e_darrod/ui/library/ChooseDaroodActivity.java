package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.library;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.List;
import java.util.Set;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.MainActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Chosen;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Guest;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiClient;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.BaseActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** Darood and duas on a page of its own (DaroodPicker): from Home, and where a form needs one. */
public final class ChooseDaroodActivity extends BaseActivity {
    private static final String EXTRA_PICK = "pick", EXTRA_NOW = "now", RESULT_ID = "id";
    private static final Set<String> MANAGERS = Set.of("super_member", "super_admin");
    @Nullable private static Boolean canAdd;            // for this run of the app, once /auth/me answers

    /** From Home: the choice opens the tasbih. */
    @NonNull
    public static Intent open(@NonNull Context ctx) {
        return new Intent(ctx, ChooseDaroodActivity.class);
    }

    /** For a result: read it with {@link #picked}. */
    @NonNull
    public static Intent pick(@NonNull Context ctx, @Nullable String now) {
        return open(ctx).putExtra(EXTRA_PICK, true).putExtra(EXTRA_NOW, now);
    }

    @Nullable
    public static String picked(@NonNull ActivityResult r) {
        return r.getResultCode() == Activity.RESULT_OK && r.getData() != null
                ? r.getData().getStringExtra(RESULT_ID) : null;
    }

    private DaroodPicker picker;

    private final ActivityResultLauncher<Intent> add = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), r -> {
                if (r.getResultCode() == RESULT_OK) picker.refresh();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_choose_darood);
        EdgeInsets.padTop(findViewById(R.id.bar));
        EdgeInsets.padBottom(findViewById(R.id.choose_list), true);
        ((TextView) findViewById(R.id.choose_title)).setText(R.string.d_tile_darood);
        String now = getIntent().getStringExtra(EXTRA_NOW);
        if (now == null && !getIntent().getBooleanExtra(EXTRA_PICK, false)) {
            List<String> recent = Chosen.recent(this);
            now = recent.isEmpty() ? null : recent.get(0);
        }
        picker = new DaroodPicker(findViewById(R.id.picker), this::choose);
        if (savedInstanceState != null) picker.filter(savedInstanceState.getString("filter", ""));
        findViewById(R.id.btn_back).setOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { if (!picker.back()) finish(); }
        });
        picker.load(now);
        checkRole();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("filter", picker.filter());
    }

    @Override
    protected void onDestroy() {
        if (picker != null) picker.close();
        super.onDestroy();
    }

    private void choose(@NonNull dto.RecitationDto r) {
        if (getIntent().getBooleanExtra(EXTRA_PICK, false)) {
            setResult(RESULT_OK, new Intent().putExtra(RESULT_ID, r.id));
        } else {
            Chosen.set(this, r.id);
            startActivity(MainActivity.tab(this, MainActivity.TAB_TASBIH));
        }
        finish();
    }

    /** Adding to the library is for its managers (the server checks too). */
    private void checkRole() {
        if (Boolean.TRUE.equals(canAdd)) offerAdd();
        if (canAdd != null || Guest.on(this)) return;
        ApiClient.get(this).me().enqueue(new Callback<dto.UserDto>() {
            @Override
            public void onResponse(@NonNull Call<dto.UserDto> call, @NonNull Response<dto.UserDto> r) {
                if (!r.isSuccessful() || r.body() == null) return;
                canAdd = r.body().role != null && MANAGERS.contains(r.body().role);
                if (canAdd && !isFinishing()) offerAdd();
            }

            @Override
            public void onFailure(@NonNull Call<dto.UserDto> call, @NonNull Throwable t) { }
        });
    }

    private void offerAdd() {
        picker.canAdd(() -> add.launch(new Intent(this, AddRecitationActivity.class)));
    }
}
