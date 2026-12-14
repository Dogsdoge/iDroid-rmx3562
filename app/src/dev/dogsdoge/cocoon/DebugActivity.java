// Modified for the Cocoon fork (RMX3562), 2026-12-14.
// SPDX-License-Identifier: GPL-3.0-or-later

package dev.dogsdoge.cocoon;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.io.File;
import java.util.Locale;

/**
 * The debug page: the app's own log and the two switches that make iOS say more, the debug
 * bundle (LogShare: the logs, the device, root's dmesg/logcat/dumpsys) and the ends of them.
 * Reached from the settings and the console; the bundle is shared with what the user picks.
 */
public final class DebugActivity extends Activity {
    private Ui ui;
    private LinearLayout body;
    private TextView logView;
    private Button collect;
    private File last;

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
        bar.setPadding(ui.dp(8), ui.dp(12), ui.dp(16), ui.dp(4));
        ImageView back = new ImageView(this);
        back.setImageResource(R.drawable.ic_back);
        back.setColorFilter(ui.textPrimary);
        back.setContentDescription(getString(R.string.back));
        back.setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12));
        back.setOnClickListener(v -> finish());
        bar.addView(back, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        TextView title = ui.label(bar, getString(R.string.debug_title), 28, ui.textPrimary);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        root.addView(bar);

        ScrollView scroll = new ScrollView(this);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(ui.dp(16), 0, ui.dp(16), ui.dp(24));
        scroll.addView(body);
        ui.column(body);
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private void render() {
        body.removeAllViews();
        last = lastBundle();

        LinearLayout switches = ui.card(body, getString(R.string.debug_switches));
        ui.switchRow(switches, getString(R.string.debug_verbose), getString(R.string.debug_verbose_detail),
                DebugLog.verbose(this), (b, on) -> {
                    DebugLog.setVerbose(this, on);
                    DebugLog.event(this, "debug", "verbose " + on);
                    refreshLog();
                });
        Switch kernel = ui.switchRow(switches, getString(R.string.debug_kernel), getString(R.string.debug_kernel_detail),
                DebugLog.kernel(this), (b, on) -> {
                    if (!DebugLog.setKernel(this, on)) toast(getString(R.string.debug_write_failed));
                });
        Switch gpu = ui.switchRow(switches, getString(R.string.debug_gpu), getString(R.string.debug_gpu_detail),
                DebugLog.gpu(this), (b, on) -> {
                    if (!DebugLog.setGpu(this, on)) toast(getString(R.string.debug_write_failed));
                });
        Switch rootSwitch = ui.switchRow(switches, getString(R.string.debug_root), getString(R.string.debug_root_detail),
                DebugLog.rootDiag(this), null);
        rootSwitch.setOnCheckedChangeListener((b, on) -> {
            if (on) askRoot(rootSwitch);
            else DebugLog.setRootDiag(this, false);
        });

        LinearLayout state = ui.card(body, getString(R.string.debug_state));
        Boolean r = DebugLog.cachedRoot();
        ui.noteRow(state, getString(R.string.debug_root_state), rootText(r), r != null && r ? ui.ok : ui.warn);
        ui.noteRow(state, getString(R.string.debug_app_log), sizeText(DebugLog.appLog(this)), ui.textSecondary);
        ui.noteRow(state, getString(R.string.debug_last_bundle),
                last == null ? getString(R.string.debug_none) : last.getName() + " · " + size(last.length()),
                ui.textSecondary);

        LinearLayout actions = ui.card(body, getString(R.string.debug_logs));
        collect = ui.button(actions, getString(R.string.debug_collect), v -> collect());
        ui.primary(collect);
        ui.row(actions, getString(R.string.debug_share_last),
                last == null ? getString(R.string.debug_none) : last.getName(),
                v -> {
                    if (last != null && last.isFile()) LogShare.share(this, last);
                });
        ui.row(actions, getString(R.string.debug_clear), getString(R.string.debug_clear_detail), v -> confirmClear());

        LinearLayout logs = ui.card(body, getString(R.string.debug_app_log));
        TextView refresh = ui.label(logs, getString(R.string.debug_refresh), 14, ui.accent);
        refresh.setPadding(ui.dp(16), ui.dp(4), ui.dp(16), ui.dp(8));
        refresh.setOnClickListener(v -> refreshLog());
        logView = new TextView(this);
        logView.setTextSize(12);
        logView.setTypeface(Typeface.MONOSPACE);
        logView.setTextColor(ui.textSecondary);
        logView.setTextIsSelectable(true);
        logView.setPadding(ui.dp(16), 0, ui.dp(16), ui.dp(16));
        logs.addView(logView);
        refreshLog();
    }

    /** Asks su in a thread: the Magisk prompt appears; the switch stays on only with uid 0. */
    private void askRoot(Switch s) {
        DebugLog.forgetRoot();
        new Thread(() -> {
            Boolean ok = DebugLog.root(this);
            runOnUiThread(() -> {
                if (ok != null && ok) {
                    DebugLog.setRootDiag(this, true);
                    toast(getString(R.string.debug_root_granted));
                } else {
                    s.setChecked(false);
                    DebugLog.setRootDiag(this, false);
                    toast(getString(R.string.debug_root_denied));
                }
                render();
            });
        }, "root-check").start();
    }

    private void collect() {
        collect.setEnabled(false);
        collect.setText(R.string.debug_collecting);
        new Thread(() -> {
            try {
                File zip = LogShare.collect(getApplicationContext());
                runOnUiThread(() -> {
                    last = zip;
                    toast(getString(R.string.debug_collected, zip.getName(), size(zip.length())));
                    render();
                });
            } catch (Exception e) {
                DebugLog.event(this, "debug", "collect failed: " + e);
                runOnUiThread(() -> {
                    toast(getString(R.string.debug_collect_failed, String.valueOf(e)));
                    render();
                });
            }
        }, "debug-collect").start();
    }

    private void confirmClear() {
        new AlertDialog.Builder(this, R.style.Idroid_Dialog)
                .setMessage(R.string.debug_clear_confirm)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.debug_clear, (d, w) -> {
                    DebugLog.appLog(this).delete();
                    new File(DebugLog.dir(this), "app.log.1").delete();
                    File[] zips = LogProvider.dir(this).listFiles((dir, name) -> name.endsWith(".zip"));
                    if (zips != null) for (File f : zips) f.delete();
                    last = null;
                    render();
                })
                .show();
    }

    private void refreshLog() {
        if (logView == null) return;
        String tail = DebugLog.tail(DebugLog.appLog(this), 150, 64 << 10);
        logView.setText(tail.isEmpty() ? getString(R.string.debug_no_log) : tail);
    }

    private File lastBundle() {
        File[] files = LogProvider.dir(this).listFiles((d, n) -> n.startsWith("cocoon-logs-") && n.endsWith(".zip"));
        if (files == null || files.length == 0) return null;
        File newest = files[0];
        for (File f : files) if (f.lastModified() > newest.lastModified()) newest = f;
        return newest;
    }

    private String rootText(Boolean r) {
        if (r == null) return getString(R.string.debug_root_unchecked);
        return getString(r ? R.string.debug_root_ok : R.string.debug_root_no);
    }

    private String sizeText(File f) {
        return f == null || !f.isFile() ? getString(R.string.debug_none) : size(f.length());
    }

    private static String size(long n) {
        if (n >= 1 << 20) return String.format(Locale.ROOT, "%.1f MB", n / (double) (1 << 20));
        return String.format(Locale.ROOT, "%.1f KB", n / 1024.0);
    }

    private void toast(String s) {
        android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show();
    }
}
