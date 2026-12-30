package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.groups;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.snackbar.Snackbar;
import com.google.gson.reflect.TypeToken;

import java.util.List;
import java.util.Locale;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.MainActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Guest;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.cache.Cached;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.cache.Prefetch;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiClient;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.auth.SignInAsk;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.HostActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.BeadRowView;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.GroupAvatarView;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Numbers;

/**
 * The Groups tab: make a group or join with a code, my groups with this week's beads,
 * Find groups, the shared khatms, and everyone's board.
 */
public final class GroupsFragment extends Fragment implements MainActivity.NavSpaceAware {
    private SwipeRefreshLayout refresh;
    @Nullable private View scroll;
    private int loading;

    public GroupsFragment() { super(R.layout.fragment_groups); }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        scroll = view.findViewById(R.id.groups_scroll);
        EdgeInsets.padTop(view.findViewById(R.id.groups_column));
        view.findViewById(R.id.groups_new).setOnClickListener(v -> startActivity(new Intent(requireContext(), CreateGroupActivity.class)));
        view.findViewById(R.id.groups_join).setOnClickListener(v -> startActivity(new Intent(requireContext(), JoinCircleActivity.class)));
        view.findViewById(R.id.groups_find).setOnClickListener(v -> startActivity(new Intent(requireContext(), FindGroupsActivity.class)));
        view.findViewById(R.id.khatm_start).setOnClickListener(v -> startActivity(StartKhatmActivity.intent(requireContext(), null)));
        view.findViewById(R.id.groups_everyone).setOnClickListener(v -> startActivity(
                HostActivity.intent(requireContext(), HostActivity.EVERYONE)));
        refresh = view.findViewById(R.id.groups_refresh);
        refresh.setColorSchemeColors(ContextCompat.getColor(requireContext(), R.color.d_accent));
        refresh.setProgressBackgroundColorSchemeColor(ContextCompat.getColor(requireContext(), R.color.d_fill));
        refresh.setOnRefreshListener(() -> load(true));
        if (getActivity() instanceof MainActivity) onNavSpace(((MainActivity) getActivity()).navSpace());
        if (savedInstanceState == null) Motion.enterStack(view.findViewById(R.id.groups_column));
    }

    @Override
    public void onNavSpace(int px) {
        if (scroll != null) scroll.setPadding(0, 0, 0, px);
    }

    @Override
    public void onDestroyView() {
        scroll = null;
        super.onDestroyView();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (guest()) return;
        load(false);
    }

    /** Without an account there is only the title and why to sign in. */
    private boolean guest() {
        if (scroll == null || !Guest.on(requireContext())) return false;
        LinearLayout column = scroll.findViewById(R.id.groups_column);
        for (int i = 1; i < column.getChildCount(); i++) column.getChildAt(i).setVisibility(View.GONE);
        SignInAsk.card(scroll.findViewById(R.id.groups_sign_in), R.string.si_groups_title, R.string.si_groups);
        refresh.setEnabled(false);
        return true;
    }

    private void load(boolean force) {
        Context app = requireContext().getApplicationContext();
        loading = 2;
        Cached.load(getViewLifecycleOwner(), app, Prefetch.MY_GROUPS, new TypeToken<List<dto.MyGroup>>() { }.getType(),
                Cached.FRESH_SHORT, force, () -> ApiClient.get(app).myGroups(), new Cached.Result<List<dto.MyGroup>>() {
                    @Override public void onData(@NonNull List<dto.MyGroup> data, boolean fromCache) { groups(data); }

                    @Override
                    public void onError(boolean hadCache, boolean offline) {
                        if (scroll == null || hadCache && !force) return;      // the saved copy is on screen
                        Snackbar.make(requireView(), R.string.error_network, Snackbar.LENGTH_LONG)
                                .setAction(R.string.action_try_again, v -> load(true)).show();
                    }

                    @Override public void onDone() { done(); }
                });
        Cached.load(getViewLifecycleOwner(), app, Khatms.MINE, new TypeToken<List<dto.Khatm>>() { }.getType(),
                Cached.FRESH_SHORT, force, () -> ApiClient.get(app).myKhatms(), new Cached.Result<List<dto.Khatm>>() {
                    @Override public void onData(@NonNull List<dto.Khatm> data, boolean fromCache) { khatms(data); }

                    @Override public void onDone() { done(); }
                });
    }

    private void done() {
        if (--loading <= 0 && scroll != null) refresh.setRefreshing(false);
    }

    private void groups(@NonNull List<dto.MyGroup> all) {
        if (scroll == null) return;
        LinearLayout rows = scroll.findViewById(R.id.groups_rows);
        rows.removeAllViews();
        for (dto.MyGroup g : all) if (!g.isGlobal) rows.addView(row(rows, g));
        scroll.findViewById(R.id.groups_empty).setVisibility(rows.getChildCount() == 0 ? View.VISIBLE : View.GONE);
    }

    @NonNull
    private View row(@NonNull ViewGroup parent, @NonNull dto.MyGroup g) {
        Context ctx = requireContext();
        View v = LayoutInflater.from(ctx).inflate(R.layout.item_group_row, parent, false);
        ((GroupAvatarView) v.findViewById(R.id.gr_avatar)).setGroup(g.avatar, g.id, g.name);
        ((TextView) v.findViewById(R.id.gr_name)).setText(g.name);
        String meta = getString(R.string.g_you_added, Groups.members(ctx, g.memberCount), Numbers.format(g.myWeekTotal));
        ((TextView) v.findViewById(R.id.gr_meta)).setText(meta);

        boolean goal = g.weeklyGoal != null && g.weeklyGoal > 0;
        BeadRowView beads = v.findViewById(R.id.gr_beads);
        TextView pct = v.findViewById(R.id.gr_pct);
        beads.setVisibility(goal ? View.VISIBLE : View.GONE);
        pct.setVisibility(goal ? View.VISIBLE : View.GONE);
        String total;
        if (goal) {
            beads.setProgress(g.weekTotal, g.weeklyGoal);
            total = getString(R.string.g_of, Numbers.format(g.weekTotal), Numbers.format(g.weeklyGoal));
            pct.setText(String.format(Locale.getDefault(), "%d%%", Math.min(100, g.weekTotal * 100 / g.weeklyGoal)));
        } else {
            total = getString(R.string.g_week_total, Numbers.format(g.weekTotal));
        }
        ((TextView) v.findViewById(R.id.gr_total)).setText(total);
        v.setContentDescription(g.name + ". " + meta + ". " + total);
        v.setOnClickListener(x -> startActivity(GroupActivity.intent(ctx, g.id)));
        return v;
    }

    private void khatms(@NonNull List<dto.Khatm> all) {
        if (scroll == null) return;
        LinearLayout rows = scroll.findViewById(R.id.khatm_rows);
        rows.removeAllViews();
        for (dto.Khatm k : all) Khatms.row(rows, k);
        scroll.findViewById(R.id.khatm_none).setVisibility(all.isEmpty() ? View.VISIBLE : View.GONE);
    }
}
