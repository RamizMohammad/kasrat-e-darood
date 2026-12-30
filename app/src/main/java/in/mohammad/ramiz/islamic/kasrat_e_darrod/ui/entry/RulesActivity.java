package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.entry;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.core.Haptics;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Rules;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.BaseActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.nav.Nav;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.Links;

/** The rules. Asked once per account (data/Rules); from More settings it is only to read. */
public final class RulesActivity extends BaseActivity {

    private static final String READ = "read";

    @NonNull
    public static Intent read(@NonNull Context ctx) {
        return new Intent(ctx, RulesActivity.class).putExtra(READ, true);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_rules);
        EdgeInsets.padSystemBars(findViewById(R.id.root), false);
        boolean read = getIntent().getBooleanExtra(READ, false);
        findViewById(R.id.btn_back).setVisibility(read ? View.VISIBLE : View.GONE);
        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        findViewById(R.id.rules_sub).setVisibility(read ? View.GONE : View.VISIBLE);
        findViewById(R.id.rules_terms).setOnClickListener(v -> Links.page(this, "rules"));
        findViewById(R.id.rules_privacy).setOnClickListener(v -> Links.page(this, "privacy"));
        View agree = findViewById(R.id.rules_agree);
        agree.setVisibility(read ? View.GONE : View.VISIBLE);
        agree.setOnClickListener(v -> {
            Haptics.click(this);
            Rules.agree(this);
            Nav.next(this);
            finish();
        });
        if (savedInstanceState == null) Motion.enterStack(findViewById(R.id.rules_column));
    }
}
