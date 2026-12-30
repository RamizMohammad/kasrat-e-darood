package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.home;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Cities;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.PrayerTimes;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.BaseActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.SimpleTextWatcher;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.LocationHelper;

/** My city, for prayer times and the Qibla: where the phone is, or one from the list on the phone. */
public final class CityActivity extends BaseActivity {
    private static final String EXTRA_HERE = "here";

    /** {@code here}: ask for the phone's location straight away. */
    @NonNull
    public static Intent intent(@NonNull Context ctx, boolean here) {
        return new Intent(ctx, CityActivity.class).putExtra(EXTRA_HERE, here);
    }

    private final ExecutorService reader = Executors.newSingleThreadExecutor();
    private final Adapter adapter = new Adapter();
    private List<Cities.City> found = new ArrayList<>();
    private volatile String query = "";
    private RecyclerView list;
    private MaterialButton hereButton;
    private TextView note;

    private final ActivityResultLauncher<String[]> permission = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), r -> {
                if (LocationHelper.hasPermission(this)) locate();
                else noFix();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_city);
        EdgeInsets.padTop(findViewById(R.id.bar));
        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        note = findViewById(R.id.city_note);
        hereButton = findViewById(R.id.city_here);
        hereButton.setOnClickListener(v -> {
            Haptics.tick(this);
            here();
        });
        list = findViewById(R.id.city_list);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(adapter);
        EdgeInsets.padBottom(list, true);
        ((EditText) findViewById(R.id.city_search)).addTextChangedListener(new SimpleTextWatcher(t -> search(String.valueOf(t))));
        search("");
        if (savedInstanceState == null && getIntent().getBooleanExtra(EXTRA_HERE, false)) here();
    }

    @Override
    protected void onDestroy() {
        reader.shutdownNow();
        super.onDestroy();
    }

    // ── Where the phone is ──────────────────────────────────────────────────

    private void here() {
        if (LocationHelper.hasPermission(this)) {
            locate();
            return;
        }
        // Refused for good before: Android then answers "no" at once, and the note says what to do.
        permission.launch(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION});
    }

    private void locate() {
        note.setVisibility(View.GONE);
        hereButton.setEnabled(false);
        hereButton.setText(R.string.p_finding);
        LocationHelper.current(this, latLon -> {
            if (isFinishing() || isDestroyed()) return;
            if (latLon == null) noFix();
            else PrayerTimes.follow(this, latLon, this::done);
        });
    }

    private void noFix() {
        hereButton.setEnabled(true);
        hereButton.setText(R.string.p_use_location);
        Motion.show(note);
    }

    // ── The list ────────────────────────────────────────────────────────────

    private void search(@NonNull String text) {
        query = text;
        Context app = getApplicationContext();
        reader.execute(() -> {
            if (!text.equals(query)) return;                    // typed on already
            List<Cities.City> r = Cities.search(app, text);
            runOnUiThread(() -> {
                if (!text.equals(query) || isFinishing()) return;
                found = r;
                adapter.notifyDataSetChanged();
                list.scrollToPosition(0);
                findViewById(R.id.city_none).setVisibility(r.isEmpty() ? View.VISIBLE : View.GONE);
            });
        });
    }

    private void done() {
        if (isFinishing() || isDestroyed()) return;
        setResult(RESULT_OK);
        finish();                                              // the screen below loads the times
    }

    private final class Adapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private static final int HEAD = 0, CITY = 1, CREDIT = 2;

        private boolean headed() { return query.trim().isEmpty(); }

        @Override public int getItemCount() { return found.isEmpty() ? 0 : found.size() + (headed() ? 2 : 1); }

        @Override
        public int getItemViewType(int p) {
            return p == getItemCount() - 1 ? CREDIT : headed() && p == 0 ? HEAD : CITY;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            return new RecyclerView.ViewHolder(LayoutInflater.from(parent.getContext()).inflate(
                    type == CITY ? R.layout.item_d_row : R.layout.item_d_head, parent, false)) { };
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder h, int p) {
            int type = getItemViewType(p);
            if (type != CITY) {
                ((TextView) h.itemView).setText(type == HEAD ? R.string.p_city_big : R.string.p_geonames);
                return;
            }
            Cities.City c = found.get(p - (headed() ? 1 : 0));
            String name = c.shown(query);
            ((TextView) h.itemView.findViewById(R.id.row_name)).setText(name);
            TextView where = h.itemView.findViewById(R.id.row_count);
            where.setVisibility(View.VISIBLE);
            where.setMaxWidth(getResources().getDisplayMetrics().widthPixels * 2 / 5);
            where.setText(c.where(Locale.getDefault()));
            h.itemView.findViewById(R.id.row_icon).setVisibility(View.GONE);
            h.itemView.setOnClickListener(v -> {
                Haptics.tick(CityActivity.this);
                PrayerTimes.choose(CityActivity.this, name, c);
                done();
            });
        }
    }
}
