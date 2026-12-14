// Modified for the Cocoon fork (RMX3562), 2026-12-14.
// SPDX-License-Identifier: GPL-3.0-or-later

package dev.dogsdoge.cocoon;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * The debug log: this app's own events in files/logs/app.log, the two switches that make iOS
 * say more (ikernel's --log and the GPU host's --trace), and the read-only root commands the
 * debug bundle gathers. The app's log is on unless the debug page turns it off; a line is
 * "yyyy-MM-dd HH:mm:ss.SSS [thread] tag: message".
 */
final class DebugLog {
    private static final String PREFS = "debug";
    private static final String VERBOSE = "verbose", KERNEL = "kernel", GPU = "gpu", ROOT = "root";
    /** kernel/main.cpp's log mask, all of its categories. */
    private static final String KERNEL_LINE = "--log trap,missing,load,vm,path,enter,caller,frames";
    /** The GPU host's option for a line a command buffer (Gpu; gpu-host.args replaces -v). */
    private static final String GPU_LINE = "--trace";
    private static final String TAG = "Cocoon/Debug";
    private static final long MAX = 4L << 20;
    private static final Object LOCK = new Object();
    private static Boolean root;

    private DebugLog() {}

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean verbose(Context c) { return prefs(c).getBoolean(VERBOSE, true); }
    static void setVerbose(Context c, boolean on) { prefs(c).edit().putBoolean(VERBOSE, on).apply(); }
    static boolean kernel(Context c) { return prefs(c).getBoolean(KERNEL, false); }
    static boolean gpu(Context c) { return prefs(c).getBoolean(GPU, false); }
    static boolean rootDiag(Context c) { return prefs(c).getBoolean(ROOT, false); }
    static void setRootDiag(Context c, boolean on) { prefs(c).edit().putBoolean(ROOT, on).apply(); }

    static File dir(Context c) {
        File d = new File(Kernel.home(c), "logs");
        if (!d.isDirectory()) d.mkdirs();
        return d;
    }

    static File appLog(Context c) { return new File(dir(c), "app.log"); }

    /** A line in the app log (and logcat), when the log is on. Cheap: a local file, a few hundred bytes. */
    static void event(Context c, String tag, String message) {
        Log.i("Cocoon/" + tag, message);
        if (!verbose(c)) return;
        synchronized (LOCK) {
            try {
                File f = appLog(c);
                if (f.length() > MAX) {
                    File old = new File(dir(c), "app.log.1");
                    if (old.exists()) old.delete();
                    if (!f.renameTo(old)) new FileWriter(f, false).close();  // cannot rotate: start afresh
                }
                FileWriter w = new FileWriter(f, true);
                try {
                    w.write(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT).format(new Date())
                            + " [" + Thread.currentThread().getName() + "] " + tag + ": " + message + "\n");
                } finally {
                    w.close();
                }
            } catch (IOException e) {
                Log.w(TAG, "cannot write app.log", e);
            }
        }
    }

    static void init(Context c) {
        installUncaught(c.getApplicationContext());
        event(c, "app", "created " + version(c) + " / " + android.os.Build.MODEL
                + " / Android " + android.os.Build.VERSION.SDK_INT);
    }

    static String version(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return "?";
        }
    }

    /** A host crash, in files/logs/crash-host-<time>.txt: the stack Android would have printed. */
    private static void installUncaught(final Context c) {
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            synchronized (LOCK) {
                try {
                    File f = new File(dir(c), "crash-host-"
                            + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date()) + ".txt");
                    FileWriter w = new FileWriter(f, false);
                    try {
                        w.write(new Date() + "\nthread: " + t.getName() + "\n" + version(c) + "\n\n");
                        java.io.PrintWriter p = new java.io.PrintWriter(w);
                        e.printStackTrace(p);
                        p.flush();
                    } finally {
                        w.close();
                    }
                } catch (IOException ignored) {
                    // the crash is on its way to Android's handler in any case
                }
            }
            if (previous != null) previous.uncaughtException(t, e);
        });
    }

    /** The cached answer of su -c id; null before the first ask (which may show the Magisk prompt). */
    static Boolean cachedRoot() {
        synchronized (LOCK) { return root; }
    }

    static Boolean root(Context c) {
        synchronized (LOCK) {
            if (root != null) return root;
        }
        String out = run(30000, 16 << 10, "su", "-c", "id");
        Boolean r = out != null && out.contains("uid=0");
        synchronized (LOCK) { root = r; }
        return r;
    }

    static void forgetRoot() { synchronized (LOCK) { root = null; } }

    static String rootRun(String command, int max) { return run(20000, max, "su", "-c", command); }

    /** A command as this app's uid (getprop, cat /proc/...), without root. */
    static String appRun(String command, int max) { return run(10000, max, "sh", "-c", command); }

    /**
     * A command's output (stdout and stderr), at most max bytes; null if it could not start.
     * The timeout ends a command that waits for a person: su, at the Magisk prompt.
     */
    private static String run(long timeout, int max, String... argv) {
        Process p;
        try {
            p = new ProcessBuilder(argv).redirectErrorStream(true).start();
        } catch (IOException e) {
            Log.w(TAG, "cannot run " + argv[0], e);
            return null;
        }
        final Process process = p;
        Thread killer = new Thread(() -> {
            try {
                Thread.sleep(timeout);
            } catch (InterruptedException e) {
                return;
            }
            process.destroyForcibly();
        }, "debug-command-timeout");
        killer.setDaemon(true);
        killer.start();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int total = 0;
        try (InputStream in = p.getInputStream()) {
            byte[] buf = new byte[16 << 10];
            for (int n; (n = in.read(buf)) > 0; ) {
                int keep = Math.min(n, max - total);
                if (keep > 0) out.write(buf, 0, keep);
                total += n;
                if (total >= max) break;  // the killer ends what is still writing
            }
        } catch (IOException ignored) {
            // what came is what the bundle gets
        }
        try {
            p.waitFor(1, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        killer.interrupt();
        return out.toString();
    }

    /** Adds or removes ikernel's detailed log (files/ikernel.args), keeping the other options. */
    static boolean setKernel(Context c, boolean on) {
        File f = new File(Kernel.home(c), "ikernel.args");
        List<String> lines = new ArrayList<>(Kernel.lines(f));
        boolean changed;
        if (on) {
            changed = !lines.contains(KERNEL_LINE);
            if (changed) lines.add(KERNEL_LINE);
        } else {
            changed = lines.removeIf(KERNEL_LINE::equals);
        }
        if (changed && !writeLines(f, lines)) return false;
        prefs(c).edit().putBoolean(KERNEL, on).apply();
        event(c, "debug", "kernel verbose " + on + " (ikernel.args)");
        return true;
    }

    /** Adds or removes the GPU host's trace (files/gpu-host.args), keeping the other options. */
    static boolean setGpu(Context c, boolean on) {
        File f = new File(Kernel.home(c), "gpu-host.args");
        List<String> lines = new ArrayList<>(Kernel.lines(f));
        boolean changed;
        if (on) {
            changed = !lines.contains(GPU_LINE);
            if (changed) lines.add(GPU_LINE);
        } else {
            changed = lines.removeIf(GPU_LINE::equals);
        }
        if (changed) {
            if (lines.isEmpty()) {
                if (f.exists() && !f.delete()) return false;
            } else if (!writeLines(f, lines)) {
                return false;
            }
        }
        prefs(c).edit().putBoolean(GPU, on).apply();
        event(c, "debug", "gpu trace " + on + " (gpu-host.args)");
        return true;
    }

    private static boolean writeLines(File f, List<String> lines) {
        try {
            File parent = f.getParentFile();
            if (parent != null && !parent.isDirectory() && !parent.mkdirs()) return false;
            FileWriter w = new FileWriter(f, false);
            try {
                for (String line : lines) w.write(line + "\n");
            } finally {
                w.close();
            }
            return true;
        } catch (IOException e) {
            Log.w(TAG, "cannot write " + f, e);
            return false;
        }
    }

    /** The last lines of a log, over at most bytes of it. */
    static String tail(File f, int lines, int bytes) {
        if (f == null || !f.isFile()) return "";
        try (java.io.RandomAccessFile r = new java.io.RandomAccessFile(f, "r")) {
            long n = Math.min(bytes, r.length());
            r.seek(r.length() - n);
            byte[] b = new byte[(int) n];
            r.readFully(b);
            String[] all = new String(b, java.nio.charset.StandardCharsets.UTF_8).split("\n");
            int from = Math.max(0, all.length - lines);
            StringBuilder s = new StringBuilder();
            for (int i = from; i < all.length; i++) s.append(all[i]).append('\n');
            return s.toString();
        } catch (IOException e) {
            return "";
        }
    }
}
