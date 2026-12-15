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
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The launcher: a home screen that never boots iOS and never forces the firmware download.
 * A quiet page with the state, one filled action and a few plain text choices above the
 * Material navigation bar.
 */
public final class HomeActivity extends Activity {
    private Ui ui;
    private TextView status;
    private Button start, stop, firmwareButton;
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
        int pad = ui.dp(24);

        FrameLayout content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout center = new LinearLayout(this);
        center.setOrientation(LinearLayout.VERTICAL);
        center.setGravity(Gravity.CENTER_HORIZONTAL);
        center.setPadding(pad, 0, pad, 0);
        content.addView(center, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        status = ui.label(center, "", 15, ui.textSecondary);
        status.setGravity(Gravity.CENTER);

        start = new Button(this);
        start.setText(R.string.home_start);
        start.setOnClickListener(v -> primary());
        ui.primary(start);
        LinearLayout.LayoutParams startLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        startLp.topMargin = ui.dp(28);
        center.addView(start, startLp);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER);
        stop = ui.button(actions, getString(R.string.home_stop), v -> stop());
        ui.flat(stop);
        stop.setVisibility(View.GONE);
        firmwareButton = ui.button(actions, getString(R.string.home_firmware),
                v -> startActivity(new Intent(this, SetupActivity.class)));
        ui.flat(firmwareButton);
        firmwareButton.setVisibility(View.GONE);
        Button install = ui.button(actions, getString(R.string.home_install), v -> InstallActivity.pick(this));
        ui.flat(install);
        LinearLayout.LayoutParams actionsLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        actionsLp.topMargin = ui.dp(8);
        center.addView(actions, actionsLp);

        TextView version = new TextView(this);
        version.setText(getString(R.string.home_version, version()));
        version.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12);
        version.setTextColor(ui.textSecondary);
        version.setAlpha(0.6f);
        FrameLayout.LayoutParams versionLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        versionLp.bottomMargin = ui.dp(16);
        content.addView(version, versionLp);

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
                firmwareButton.setVisibility(fw ? View.VISIBLE : View.GONE);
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
