// Modified for the Cocoon fork (RMX3562), 2026-12-14.
// SPDX-License-Identifier: GPL-3.0-or-later

package dev.dogsdoge.cocoon;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * The launcher: a home screen that never boots iOS and never forces the firmware download.
 * Installing the firmware, starting the system, the console and the settings are separate
 * choices. The first run is a status line, not a wall. Google-native: a large title, one
 * filled action, a section of icon rows and the Material navigation bar.
 */
public final class HomeActivity extends Activity {
    private Ui ui;
    private TextView status;
    private Button start, stop;
    private boolean firmware, running, setup;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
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

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(pad, ui.dp(24), pad, 0);
        TextView title = ui.label(head, "Cocoon", 30, ui.textPrimary);
        title.setTypeface(Ui.medium());
        status = ui.label(head, "", 14, ui.textSecondary);
        status.setPadding(0, ui.dp(4), 0, ui.dp(18));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        start = ui.button(actions, getString(R.string.home_start), v -> primary());
        ui.primary(start);
        stop = ui.button(actions, getString(R.string.home_stop), v -> stop());
        ui.flat(stop);
        stop.setVisibility(View.GONE);
        head.addView(actions);
        root.addView(head);

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);

        LinearLayout menu = ui.card(body, getString(R.string.home_menu));
        ui.row(menu, getString(R.string.home_firmware), getString(R.string.home_firmware_detail),
                R.drawable.ic_download, v -> startActivity(new Intent(this, SetupActivity.class)));
        ui.row(menu, getString(R.string.home_install), getString(R.string.home_install_detail),
                R.drawable.ic_apk, v -> InstallActivity.pick(this));
        TextView version = ui.label(body, getString(R.string.home_version, version()), 12, ui.textSecondary);
        version.setPadding(ui.dp(16), ui.dp(20), 0, ui.dp(24));

        root.addView(ui.navBar(this, Ui.NAV_HOME));
        refresh();
    }

    private void primary() {
        if (!firmware || setup) {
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
            boolean needsSetup = Setup.needed(app);
            boolean run = fw && !needsSetup && Kernel.running(app);
            DebugLog.event(app, "home", "firmware=" + fw + " setup=" + needsSetup + " running=" + run);
            runOnUiThread(() -> {
                firmware = fw;
                setup = needsSetup;
                running = run;
                if (!fw) {
                    status.setText(R.string.home_no_firmware);
                    start.setText(R.string.home_setup);
                } else if (needsSetup) {
                    status.setText(R.string.home_setup_needed);
                    start.setText(R.string.home_finish_setup);
                } else if (run) {
                    status.setText(R.string.home_running);
                    start.setText(R.string.home_enter);
                } else {
                    status.setText(R.string.home_stopped);
                    start.setText(R.string.home_start);
                }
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
