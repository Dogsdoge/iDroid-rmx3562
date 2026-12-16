// Modified for the Cocoon fork (RMX3562), 2026-12-16.
// SPDX-License-Identifier: GPL-3.0-or-later

package dev.dogsdoge.cocoon;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * The launcher: the state of the system, one filled action, and two quiet rows above the
 * Material navigation bar. It never boots the guest by itself.
 */
public final class HomeActivity extends Activity {
    private Ui ui;
    private TextView status;
    private Button start, stop, install;
    private LinearLayout rows;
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

        ScrollView scroll = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = ui.dp(24);
        content.setPadding(pad, ui.dp(36), pad, ui.dp(16));
        scroll.addView(content, new ScrollView.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView title = ui.label(content, "Cocoon", 30, ui.textPrimary);
        title.setTypeface(Ui.medium());

        status = ui.label(content, "", 15, ui.textSecondary);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = ui.dp(6);
        status.setLayoutParams(slp);

        start = new Button(this);
        start.setAllCaps(false);
        start.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        start.setTypeface(Ui.medium());
        start.setOnClickListener(v -> primary());
        ui.primary(start);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ui.dp(52));
        blp.topMargin = ui.dp(24);
        content.addView(start, blp);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        stop = ui.button(actions, getString(R.string.home_stop), v -> stop());
        ui.flat(stop);
        install = ui.button(actions, getString(R.string.home_install), v -> InstallActivity.pick(this));
        ui.flat(install);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        alp.topMargin = ui.dp(4);
        content.addView(actions, alp);

        rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        content.addView(rows, ui.wrap(ui.dp(20)));

        TextView version = ui.label(content, getString(R.string.home_version, version()), 12, ui.textSecondary);
        version.setAlpha(0.6f);
        version.setGravity(Gravity.CENTER);
        version.setPadding(0, ui.dp(24), 0, 0);

        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
        root.addView(ui.navBar(this, Ui.NAV_HOME));
        setContentView(root);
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
                renderRows();
            });
        }, "home-status").start();
    }

    private void renderRows() {
        rows.removeAllViews();
        Device cur = Device.current(this);
        LinearLayout g = ui.card(rows, getString(R.string.settings_firmware));
        ui.row(g, getString(R.string.settings_firmware_version),
                getString(R.string.settings_device_version_detail, cur.system, cur.version, cur.name),
                v -> chooseFirmware());
        ui.footer(g, getString(cur.installed(this) ? R.string.settings_firmware_installed
                : R.string.settings_firmware_missing));
    }

    private void chooseFirmware() {
        Device[] devices = Device.listed();
        Device cur = Device.current(this);
        String[] labels = new String[devices.length];
        int checked = 0;
        for (int i = 0; i < devices.length; i++) {
            labels[i] = getString(R.string.settings_device_version_detail, devices[i].system, devices[i].version,
                    devices[i].name) + (devices[i].installed(this) ? " ✓" : "");
            if (devices[i] == cur) checked = i;
        }
        ui.choose(getString(R.string.settings_device_choose), labels, checked, which -> {
            Device d = devices[which];
            if (d == Device.current(this)) return;
            if (DownloadService.running()) {
                android.widget.Toast.makeText(this, R.string.settings_device_busy, android.widget.Toast.LENGTH_LONG).show();
                return;
            }
            final Context app = getApplicationContext();
            new Thread(() -> {
                Kernel.switchTo(app, d);
                runOnUiThread(this::refresh);
            }, "switch device").start();
        });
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
