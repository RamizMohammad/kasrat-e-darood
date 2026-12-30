package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.groups;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.google.android.material.snackbar.Snackbar;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.BaseActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.GroupAvatarView;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.GroupLook;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;

/** A group's code in large letters, and one button that sends it on. Also shown when a group is new. */
public final class InviteActivity extends BaseActivity {
    private static final String NAME = "name", CODE = "code", AVATAR = "avatar", ID = "id", FRESH = "fresh";

    @NonNull
    static Intent intent(@NonNull Context ctx, @NonNull dto.GroupDetail g, boolean fresh) {
        return new Intent(ctx, InviteActivity.class).putExtra(NAME, g.name).putExtra(CODE, g.inviteCode)
                .putExtra(AVATAR, g.avatar).putExtra(ID, g.id).putExtra(FRESH, fresh);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Intent in = getIntent();
        String name = in.getStringExtra(NAME), code = in.getStringExtra(CODE), avatar = in.getStringExtra(AVATAR),
                id = in.getStringExtra(ID);
        if (name == null || code == null) {
            finish();
            return;
        }
        setContentView(R.layout.activity_invite);
        View root = findViewById(R.id.root);
        root.setBackgroundColor(GroupLook.ground(this, GroupLook.colour(avatar, id)));
        EdgeInsets.padSystemBars(root, false);
        GroupLook.lightBars(this, true);
        ((GroupAvatarView) findViewById(R.id.invite_badge)).setGroup(avatar, id, name);
        boolean fresh = in.getBooleanExtra(FRESH, false);
        ((TextView) findViewById(R.id.invite_title)).setText(getString(fresh ? R.string.g_ready : R.string.g_invite_to, name));
        letters(findViewById(R.id.invite_code), code);
        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        View later = findViewById(R.id.invite_later);
        later.setOnClickListener(v -> finish());
        later.setVisibility(fresh ? View.VISIBLE : View.GONE);
        findViewById(R.id.invite_copy).setOnClickListener(v -> copy(code));
        findViewById(R.id.invite_send).setOnClickListener(v -> GroupActivity.shareCode(this, name, code));
        if (savedInstanceState == null) Motion.enterStack(findViewById(R.id.invite_column));
    }

    private void letters(@NonNull LinearLayout row, @NonNull String code) {
        float dp = getResources().getDisplayMetrics().density;
        for (int i = 0; i < code.length(); i++) {
            TextView t = new TextView(this);
            t.setTextAppearance(R.style.TextAppearance_D_Title);
            t.setTextColor(ContextCompat.getColor(this, R.color.d_on_teal));
            t.setTextSize(28);
            t.setGravity(Gravity.CENTER);
            t.setText(String.valueOf(code.charAt(i)));
            t.setBackgroundResource(R.drawable.bg_d_code_on_group);
            t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Math.round(68 * dp), 1f);
            if (i > 0) lp.setMarginStart(Math.round(6 * dp));
            row.addView(t, lp);
        }
        // Read out letter by letter, not as a word.
        row.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        row.setContentDescription(getString(R.string.g_code_cd, String.join(" ", code.split(""))));
    }

    private void copy(@NonNull String code) {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText(getString(R.string.groups_invite_code), code));
        Haptics.click(this);
        Snackbar.make(findViewById(R.id.root), getString(R.string.groups_code_copied, code), Snackbar.LENGTH_SHORT)
                .setAnchorView(R.id.invite_send).show();
    }
}
