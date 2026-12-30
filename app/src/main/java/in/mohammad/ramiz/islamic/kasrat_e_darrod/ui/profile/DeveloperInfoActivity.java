package in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.profile;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.BuildConfig;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.R;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.base.BaseActivity;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.components.SettingRows;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.EdgeInsets;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Motion;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.util.Links;

/** P3 · About (screen 33): the app, who made it, how to reach him, privacy. */
public class DeveloperInfoActivity extends BaseActivity {

    private static final String WEBSITE = "https://mohammadramiz.in";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_developer_info);
        EdgeInsets.padSystemBars(findViewById(R.id.root), false);
        findViewById(R.id.btn_back).setOnClickListener(v -> finish());

        ((TextView) findViewById(R.id.about_version))
                .setText(getString(R.string.me_version, BuildConfig.VERSION_NAME));

        LinearLayout people = findViewById(R.id.about_people);
        SettingRows.line(people, R.drawable.ic_d_user, getString(R.string.about_developer_name),
                getString(R.string.about_developer), null, null);
        SettingRows.line(people, R.drawable.ic_d_mail, getString(R.string.contact), Links.MAIL, null, v -> Links.write(this));
        SettingRows.line(people, R.drawable.ic_d_globe, getString(R.string.about_website), "mohammadramiz.in", null,
                v -> Links.open(this, new Intent(Intent.ACTION_VIEW, Uri.parse(WEBSITE))));
        if (savedInstanceState == null) Motion.enterStack(findViewById(R.id.about_column));
    }
}
