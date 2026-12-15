// Modified for the Cocoon fork (RMX3562), 2026-12-14.
// SPDX-License-Identifier: GPL-3.0-or-later

package dev.dogsdoge.cocoon;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;

/** A read-only console: the system, the host interfaces, and the ends of both logs. */
public final class ConsoleActivity extends Activity {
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

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(ui.dp(20), ui.dp(20), ui.dp(8), ui.dp(4));
        TextView title = ui.label(bar, getString(R.string.console_title), 30, ui.textPrimary);
        title.setTypeface(Ui.medium());
        title.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        ImageView refresh = ui.icon(R.drawable.ic_refresh, ui.accent);
        refresh.setContentDescription(getString(R.string.console_refresh));
        refresh.setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12));
        TypedValue ripple = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, ripple, true);
        refresh.setBackgroundResource(ripple.resourceId);
        refresh.setOnClickListener(v -> refresh());
        bar.addView(refresh, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        root.addView(bar);

        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
        root.addView(ui.navBar(this, Ui.NAV_CONSOLE));
        setContentView(root);
        refresh();
    }

    private void refresh() {
        body.removeAllViews();
        TextView reading = ui.label(body, getString(R.string.console_reading), 14, ui.textSecondary);
        reading.setPadding(ui.dp(16), ui.dp(8), ui.dp(16), 0);
        final Context app = getApplicationContext();
        new Thread(() -> {
            boolean firmware = Kernel.hasFirmware(app);
            boolean running = firmware && Kernel.running(app);
            File home = Kernel.home(app);
            String kernel = tail(new File(home, "ikernel.log"), 40);
            String gpu = tail(new File(home, "gpu-host.log"), 40);
            runOnUiThread(() -> render(firmware, running, kernel, gpu));
        }, "console").start();
    }

    private void render(boolean firmware, boolean running, String kernel, String gpu) {
        body.removeAllViews();
        LinearLayout s = ui.card(body, getString(R.string.console_state));
        ui.noteRow(s, getString(R.string.console_system),
                getString(running ? R.string.home_running : R.string.home_stopped),
                running ? ui.ok : ui.textSecondary);
        ui.noteRow(s, getString(R.string.console_firmware),
                getString(firmware ? R.string.console_yes : R.string.console_no),
                firmware ? ui.ok : ui.warn);
        ui.noteRow(s, getString(R.string.console_device), Device.current(this).name, ui.textSecondary);
        ui.noteRow(s, getString(R.string.interfaces_version, HostInterfaces.VERSION), null, ui.textSecondary);

        boolean anyInterface = false;
        for (HostInterfaces.Entry e : HostInterfaces.entries()) {
            if (HostInterfaces.status(this, e) != R.string.interface_planned) anyInterface = true;
        }
        if (anyInterface) {
            LinearLayout g = ui.card(body, getString(R.string.interfaces_group));
            for (HostInterfaces.Entry e : HostInterfaces.entries()) {
                int status = HostInterfaces.status(this, e);
                if (status == R.string.interface_planned) continue;
                int color = status == R.string.interface_available ? ui.ok : ui.warn;
                ui.noteRow(g, getString(e.label), getString(status), color);
            }
        }

        LinearLayout k = ui.card(body, getString(R.string.console_log_kernel));
        if (kernel == null) ui.noteRow(k, getString(R.string.console_no_log), null, ui.textSecondary);
        else ui.code(k, kernel);
        LinearLayout h = ui.card(body, getString(R.string.console_log_gpu));
        if (gpu == null) ui.noteRow(h, getString(R.string.console_no_log), null, ui.textSecondary);
        else ui.code(h, gpu);

        LinearLayout d = ui.card(body, getString(R.string.console_debug));
        ui.row(d, getString(R.string.debug_title), getString(R.string.console_debug_detail),
                v -> startActivity(new android.content.Intent(this, DebugActivity.class)));
    }

    private static String tail(File f, int lines) {
        if (!f.isFile()) return null;
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            long length = r.length();
            long start = Math.max(0, length - 16384);
            r.seek(start);
            byte[] b = new byte[(int) (length - start)];
            r.readFully(b);
            String[] all = new String(b, StandardCharsets.UTF_8).split("\n");
            int from = Math.max(0, all.length - lines);
            StringBuilder out = new StringBuilder();
            for (int i = from; i < all.length; i++) out.append(all[i]).append('\n');
            return out.toString();
        } catch (IOException e) {
            return null;
        }
    }
}
