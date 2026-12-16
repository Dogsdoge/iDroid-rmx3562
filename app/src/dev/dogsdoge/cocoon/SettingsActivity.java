// Modified for the Cocoon fork (RMX3562), 2026-12-16.
// SPDX-License-Identifier: GPL-3.0-or-later

package dev.dogsdoge.cocoon;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * The whole settings, kept deliberately small: which firmware (iOS 27.2.1 on the iPhone 14
 * or iOS 16.7.16 on the iPhone X), the Mali-G610's GPU options in place of Adreno's, and
 * a link to the logs and the source. Nothing else.
 */
public final class SettingsActivity extends Activity {
    static final String SITE = "https://github.com/Dogsdoge/iDroid-rmx3562";
    static final String SOURCE = "https://github.com/Dogsdoge/iDroid-rmx3562/tree/rmx3562";

    private Ui ui;
    private LinearLayout body;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        WindowBrightness.apply(this);
        ui = new Ui(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(ui.bg);
        root.setFitsSystemWindows(true);

        TextView title = ui.label(root, getString(R.string.settings_title), 30, ui.textPrimary);
        title.setTypeface(Ui.medium());
        title.setPadding(ui.dp(24), ui.dp(36), ui.dp(24), ui.dp(8));

        ScrollView scroll = new ScrollView(this);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(ui.dp(16), 0, ui.dp(16), ui.dp(24));
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
        root.addView(ui.navBar(this, Ui.NAV_SETTINGS));
        setContentView(root);
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (body != null) render();
    }

    private void render() {
        body.removeAllViews();
        Device cur = Device.current(this);

        LinearLayout fw = ui.card(body, getString(R.string.settings_firmware));
        ui.row(fw, getString(R.string.settings_firmware_version),
                getString(R.string.settings_device_version_detail, cur.system, cur.version, cur.name),
                v -> chooseFirmware());
        ui.row(fw, getString(R.string.settings_firmware_install), getString(R.string.settings_firmware_install_detail),
                v -> startActivity(new Intent(this, SetupActivity.class)));
        ui.footer(fw, getString(cur.installed(this) ? R.string.settings_firmware_installed
                : R.string.settings_firmware_missing));

        LinearLayout gpu = ui.card(body, getString(R.string.settings_gpu));
        ui.row(gpu, getString(R.string.settings_gpu_driver_label), getString(Gpu.DriverMode.current(this).label),
                v -> chooseDriver());
        ui.row(gpu, getString(R.string.settings_panvk_label), getString(Gpu.PanvkMode.current(this).label),
                v -> choosePanvk());
        ui.footer(gpu, getString(R.string.settings_gpu_next_boot));

        LinearLayout dbg = ui.card(body, getString(R.string.settings_debug_section));
        ui.row(dbg, getString(R.string.debug_title), getString(R.string.settings_debug_detail),
                v -> startActivity(new Intent(this, DebugActivity.class)));

        LinearLayout about = ui.card(body, getString(R.string.settings_about_section));
        ui.row(about, getString(R.string.settings_version_label), UpdateCheck.currentVersion(this), null);
        ui.row(about, getString(R.string.settings_source_label), getString(R.string.settings_source_detail),
                v -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(SITE))));
        ui.footer(about, SOURCE);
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
                runOnUiThread(this::render);
            }, "switch device").start();
        });
    }

    private void chooseDriver() {
        Gpu.DriverMode[] modes = Gpu.DriverMode.values();
        String[] labels = new String[modes.length];
        for (int i = 0; i < modes.length; i++) labels[i] = getString(modes[i].label);
        ui.choose(getString(R.string.settings_gpu_driver_label), labels, Gpu.DriverMode.current(this).ordinal(),
                which -> {
                    modes[which].save(this);
                    render();
                });
    }

    private void choosePanvk() {
        Gpu.PanvkMode[] modes = Gpu.PanvkMode.values();
        String[] labels = new String[modes.length];
        for (int i = 0; i < modes.length; i++) labels[i] = getString(modes[i].label);
        ui.choose(getString(R.string.settings_panvk_label), labels, Gpu.PanvkMode.current(this).ordinal(),
                which -> {
                    modes[which].save(this);
                    render();
                });
    }

    /** The device and app facts the log archive starts with (LogShare). */
    static String device(Context c) {
        StringBuilder s = new StringBuilder();
        s.append("- Cocoon: ").append(UpdateCheck.currentVersion(c)).append('\n');
        s.append("- Device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(" (").append(Build.DEVICE).append(")\n");
        if (Build.VERSION.SDK_INT >= 31) s.append("- SoC: ").append(Build.SOC_MANUFACTURER).append(' ').append(Build.SOC_MODEL).append('\n');
        else s.append("- Hardware: ").append(Build.HARDWARE).append('\n');
        s.append("- Android: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        s.append("- ROM: ").append(Build.DISPLAY).append('\n');
        s.append("- Kernel: ").append(Setup.kernelRelease()).append('\n');
        s.append("- Memory: ").append(Setup.bytes(Setup.totalMemory(c))).append('\n');
        Setup.CpuCheck cpu = Setup.checkCpu();
        String missing = cpu.missingRequired;
        s.append("- CPU: ").append(missing == null ? "ok" : missing.isEmpty() ? "not arm64" : "missing " + missing)
                .append(cpu.emulated == null ? "" : ", in software: " + cpu.emulated).append('\n');
        s.append("- Setup: ").append(Setup.needed(c) ? "not done" : "done")
                .append(", firmware ").append(Kernel.hasFirmware(c) ? "installed" : "not installed").append('\n');
        return s.toString();
    }
}
