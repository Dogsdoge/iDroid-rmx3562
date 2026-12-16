// Modified for the Cocoon fork (RMX3562), 2026-12-16.
// SPDX-License-Identifier: GPL-3.0-or-later

package dev.dogsdoge.cocoon;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;

/** The log screen: the ends of the kernel's and the GPU host's logs, and nothing else. */
public final class ConsoleActivity extends Activity {
    private Ui ui;
    private TextView logView, state;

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
        bar.setPadding(ui.dp(24), ui.dp(36), ui.dp(16), ui.dp(8));
        TextView title = ui.label(bar, getString(R.string.console_log_title), 30, ui.textPrimary);
        title.setTypeface(Ui.medium());
        title.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        TextView refresh = ui.label(bar, getString(R.string.console_refresh), 15, ui.accent);
        refresh.setPadding(ui.dp(12), ui.dp(8), ui.dp(4), ui.dp(8));
        refresh.setOnClickListener(v -> refresh());
        bar.addView(refresh);
        root.addView(bar);

        state = ui.label(root, "", 13, ui.textSecondary);
        state.setPadding(ui.dp(24), 0, ui.dp(24), ui.dp(8));

        ScrollView scroll = new ScrollView(this);
        logView = new TextView(this);
        logView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        logView.setTextColor(ui.textPrimary);
        logView.setTypeface(android.graphics.Typeface.MONOSPACE);
        logView.setTextIsSelectable(true);
        logView.setPadding(ui.dp(20), ui.dp(4), ui.dp(20), ui.dp(20));
        logView.setLineSpacing(0, 1.25f);
        scroll.addView(logView);
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
        root.addView(ui.navBar(this, Ui.NAV_CONSOLE));
        setContentView(root);
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (logView != null) refresh();
    }

    private void refresh() {
        state.setText(R.string.console_reading);
        final Context app = getApplicationContext();
        new Thread(() -> {
            File home = Kernel.home(app);
            String k = tail(new File(home, "ikernel.log"));
            String g = tail(new File(home, "gpu-host.log"));
            StringBuilder b = new StringBuilder();
            b.append("── ikernel ──\n").append(k == null ? "(no log)" : k).append('\n');
            b.append("── gpu-host ──\n").append(g == null ? "(no log)" : g);
            runOnUiThread(() -> {
                logView.setText(b.toString());
                state.setText(R.string.console_refresh_done);
            });
        }, "console").start();
    }

    private static String tail(File f) {
        if (!f.isFile()) return null;
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            long length = r.length();
            long start = Math.max(0, length - 16384);
            r.seek(start);
            byte[] b = new byte[(int) (length - start)];
            r.readFully(b);
            String[] all = new String(b, StandardCharsets.UTF_8).split("\n");
            int from = Math.max(0, all.length - 120);
            StringBuilder out = new StringBuilder();
            for (int i = from; i < all.length; i++) out.append(all[i]).append('\n');
            return out.toString();
        } catch (IOException e) {
            return null;
        }
    }
}
