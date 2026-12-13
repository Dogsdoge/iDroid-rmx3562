// SPDX-License-Identifier: GPL-3.0-or-later

package dev.idroid.panel;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * The launcher: a home screen that never boots iOS by itself. Start opens the panel, which
 * boots; Enter opens it when a system already answers. The first run is the guide's.
 */
public final class HomeActivity extends Activity {
    private Ui ui;
    private TextView status;
    private Button start, stop;
    private boolean firmware, running;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (Setup.needed(this)) {
            startActivity(new Intent(this, SetupActivity.class));
            finish();
            return;
        }
        WindowBrightness.apply(this);
        ui = new Ui(this);
        build();
    }

    private void build() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(ui.bg);
        root.setFitsSystemWindows(true);
        int pad = ui.dp(20);
        root.setPadding(pad, ui.dp(24), pad, pad);

        TextView title = ui.label(root, "iDroid", 30, ui.textPrimary);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        status = ui.label(root, "", 14, ui.textSecondary);
        status.setPadding(0, ui.dp(4), 0, ui.dp(18));

        start = ui.button(root, getString(R.string.home_start), v -> primary());
        ui.primary(start);
        stop = ui.button(root, getString(R.string.home_stop), v -> stop());
        ui.flat(stop);
        stop.setVisibility(View.GONE);

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);

        LinearLayout menu = ui.card(body, getString(R.string.home_menu));
        ui.row(menu, getString(R.string.home_console), getString(R.string.home_console_detail),
                v -> startActivity(new Intent(this, ConsoleActivity.class)));
        ui.row(menu, getString(R.string.home_settings), getString(R.string.home_settings_detail),
                v -> startActivity(new Intent(this, SettingsActivity.class)));
        ui.row(menu, getString(R.string.home_install), getString(R.string.home_install_detail),
                v -> InstallActivity.pick(this));
        TextView version = ui.label(body, getString(R.string.home_version, version()), 12, ui.textSecondary);
        version.setPadding(ui.dp(4), ui.dp(20), 0, 0);

        refresh();
    }

    private void primary() {
        if (!firmware) {
            startActivity(new Intent(this, SetupActivity.class));
            return;
        }
        startActivity(new Intent(this, MainActivity.class));
    }

    private void stop() {
        stop.setEnabled(false);
        new Thread(() -> {
            Kernel.shutdown();
            runOnUiThread(() -> {
                stop.setEnabled(true);
                refresh();
            });
        }, "home-stop").start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (status != null) refresh();
    }

    private void refresh() {
        final Context app = getApplicationContext();
        status.setText(R.string.home_checking);
        new Thread(() -> {
            boolean fw = Kernel.hasFirmware(app);
            boolean run = fw && Kernel.running(app);
            runOnUiThread(() -> {
                firmware = fw;
                running = run;
                if (!fw) status.setText(R.string.home_no_firmware);
                else if (run) status.setText(R.string.home_running);
                else status.setText(R.string.home_stopped);
                start.setText(run ? R.string.home_enter : fw ? R.string.home_start : R.string.home_setup);
                stop.setVisibility(run ? View.VISIBLE : View.GONE);
            });
        }, "home-status").start();
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        InstallActivity.picked(this, request, result, data);
    }

    private String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return "?";
        }
    }
}
