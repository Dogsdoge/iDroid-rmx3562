// Modified for the Cocoon fork (RMX3562), 2026-12-14.
// SPDX-License-Identifier: GPL-3.0-or-later

package dev.dogsdoge.cocoon;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;
import android.os.PowerManager;
import android.os.StatFs;
import android.os.SystemClock;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * The logs, for a problem's report: one ZIP archive, shared with what the user picks (the
 * settings' and the debug page's "collect"), through LogProvider. In it: this device and app
 * (SettingsActivity.device, meta), what files/ holds, this app's own log and its host crashes,
 * ikernel's log and those of the GPU's host and the firmware's preparation, the debugging
 * files beside them, iOS's crash reports, and — with the debug page's root switch on and su
 * granted — logcat, dmesg, getprop, dumpsys and ps, which only root may read. A log is its
 * last LOG_TAIL bytes: ikernel's grows for as long as iOS runs.
 */
final class LogShare {
    private static final long LOG_TAIL = 16L << 20, LOGCAT_TAIL = 4L << 20, CRASH_TAIL = 1L << 20;
    private static final int CRASH_REPORTS = 30;
    private static final String[] LOGS = {"ikernel.log", "gpu-host.log", "gpu-probe.log", "fwprep.log", "fwprep-job.log", "fwprep-registry.log"};
    private static final String[] SETTINGS = {"ikernel.args", "ikernel.run", "gpu-host.args"};
    private static final String[] CRASH_DIRS = {
        "root/private/var/mobile/Library/Logs/CrashReporter", "root/private/var/root/Library/Logs/CrashReporter",
    };

    private LogShare() {}

    /** Writes the archive (on a thread of the caller's: it reads megabytes) and returns it. */
    static File collect(Context c) throws IOException {
        File dir = LogProvider.dir(c);
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("no " + dir);
        File[] old = dir.listFiles();
        if (old != null) for (File f : old) f.delete();  // an archive is shared once

        String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date());
        File zip = new File(dir, "cocoon-logs-" + stamp + ".zip");
        File home = Kernel.home(c);
        boolean root = DebugLog.rootDiag(c) && Boolean.TRUE.equals(DebugLog.root(c));
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
            text(out, "meta.txt", meta(c));
            text(out, "device.txt", "Collected " + new Date() + "\n\n" + SettingsActivity.device(c)
                    + "- Saved IPv4 default route: " + NetworkSummary.ipv4(new File(home, "network-v4"))
                    + "\n\n" + listing(home));
            for (String name : LOGS) tail(out, name, new File(home, name), LOG_TAIL);
            for (String name : SETTINGS) tail(out, name, new File(home, name), LOG_TAIL);
            tail(out, "app.log", DebugLog.appLog(c), 4L << 20);
            tail(out, "logs/app.log.1", new File(DebugLog.dir(c), "app.log.1"), 4L << 20);
            hostCrashes(out, c);
            guestCrashes(out, home);
            if (root) command(out, "logcat.txt", "logcat -d -v threadtime", 8 << 20, true);
            else logcat(out);
            command(out, "props.txt", "getprop", 1 << 20, root);
            command(out, "proc.txt",
                    "cat /proc/meminfo /proc/loadavg /proc/pressure/cpu /proc/pressure/io /proc/pressure/memory",
                    1 << 20, false);
            if (root) {
                command(out, "dmesg.txt", "dmesg", 4 << 20, true);
                command(out, "dumpsys-meminfo.txt", "dumpsys meminfo " + c.getPackageName(), 1 << 20, true);
                command(out, "dumpsys-package.txt", "dumpsys package " + c.getPackageName(), 1 << 20, true);
                command(out, "dumpsys-activity.txt", "dumpsys activity activities", 1 << 20, true);
                command(out, "dumpsys-window.txt", "dumpsys window windows", 1 << 20, true);
                command(out, "dumpsys-battery.txt", "dumpsys battery", 1 << 20, true);
                command(out, "threads.txt", "ps -AT", 1 << 20, true);
            }
            for (String d : CRASH_DIRS) crashReports(out, new File(home, d));
        }
        return zip;
    }

    static void shareSummary(Activity a, String text) {
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, text);
        a.startActivity(Intent.createChooser(send, a.getString(R.string.exit_title)));
    }

    /** The share sheet, for an archive collect made. */
    static void share(Activity a, File zip) {
        android.net.Uri uri = LogProvider.uri(zip);
        Intent send = new Intent(Intent.ACTION_SEND)
                .setType("application/zip")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_SUBJECT, zip.getName())
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newRawUri(zip.getName(), uri));  // the grant reaches the chooser's pick
        Intent chooser = Intent.createChooser(send, a.getString(R.string.settings_logs));
        // Not to iOS: InstallActivity takes ZIP files too.
        chooser.putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS,
                new android.content.ComponentName[] {new android.content.ComponentName(a, InstallActivity.class)});
        a.startActivity(chooser);
    }

    // ---- what the archive says about the phone and the app before the logs ----

    private static String meta(Context c) {
        StringBuilder m = new StringBuilder();
        m.append("Cocoon ").append(DebugLog.version(c)).append(" (").append(c.getPackageName()).append(")\n");
        m.append("Collected ").append(new Date()).append("\n\n");
        m.append("device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(" (").append(Build.DEVICE).append(")\n");
        m.append("android: ").append(Build.VERSION.RELEASE).append(" / API ").append(Build.VERSION.SDK_INT).append('\n');
        m.append("build: ").append(Build.FINGERPRINT).append('\n');
        m.append("kernel: ").append(System.getProperty("os.version")).append('\n');
        Device d = Device.current(c);
        m.append("profile: ").append(d.name).append(" / ").append(d.system).append(' ').append(d.version)
                .append(" (").append(d.build).append(")\n");
        ActivityManager.MemoryInfo ram = new ActivityManager.MemoryInfo();
        ((ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(ram);
        m.append("ram: ").append(ram.availMem >> 20).append(" MB free of ").append(ram.totalMem >> 20).append(" MB\n");
        StatFs fs = new StatFs(Kernel.home(c).getPath());
        m.append("storage: ").append(fs.getAvailableBytes() >> 20).append(" MB free of ")
                .append(fs.getTotalBytes() >> 20).append(" MB\n");
        Intent battery = null;
        try {
            battery = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        } catch (RuntimeException e) {
            m.append("battery: unavailable (").append(e).append(")\n");
        }
        if (battery != null) {
            m.append("battery: ").append(battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)).append('/')
                    .append(battery.getIntExtra(BatteryManager.EXTRA_SCALE, -1))
                    .append(" status=").append(battery.getIntExtra(BatteryManager.EXTRA_STATUS, -1))
                    .append(" temp=").append(battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1)).append('\n');
        }
        if (Build.VERSION.SDK_INT >= 29) {
            PowerManager power = c.getSystemService(PowerManager.class);
            if (power != null) m.append("thermal: ").append(power.getCurrentThermalStatus()).append('\n');
        }
        m.append("phantom: ").append(Setup.phantom(c)).append('\n');
        m.append("setup needed: ").append(Setup.needed(c)).append('\n');
        m.append("firmware: ").append(Kernel.hasFirmware(c)).append(" running: ").append(Kernel.running(c)).append('\n');
        BootStats b = Kernel.stats;
        if (b != null) synchronized (b) {
            long now = SystemClock.elapsedRealtime();
            m.append("boot: failed=").append(b.failed).append(" gpu=").append(b.gpu)
                    .append(" ended=").append(b.ended())
                    .append(" launched=").append(seconds(b.launched, b.start))
                    .append(" connected=").append(seconds(b.connected, b.start))
                    .append(" first=").append(seconds(b.first, b.start))
                    .append(" ready=").append(seconds(b.ready, b.start))
                    .append(" fps=").append(b.fps)
                    .append(" sampled=").append(seconds(b.sampled, b.start))
                    .append(" now=").append(seconds(now, b.start)).append('\n');
        }
        for (HostInterfaces.Entry e : HostInterfaces.entries())
            m.append("interface ").append(c.getString(e.label)).append(": ")
                    .append(c.getString(HostInterfaces.status(c, e))).append('\n');
        m.append("debug: verbose=").append(DebugLog.verbose(c))
                .append(" kernel=").append(DebugLog.kernel(c))
                .append(" gpu=").append(DebugLog.gpu(c))
                .append(" root=").append(DebugLog.rootDiag(c)).append('\n');
        Boolean r = DebugLog.cachedRoot();
        m.append("root: ").append(r == null ? "unchecked" : r ? "yes" : "no").append('\n');
        return m.toString();
    }

    private static String seconds(long stamp, long base) {
        return stamp < 0 ? "—" : String.format(Locale.ROOT, "%.1fs", Math.max(0, stamp - base) / 1000.0);
    }

    /** A command's output: as this app (getprop, /proc) or, when asked, through su. */
    private static void command(ZipOutputStream out, String name, String command, int max, boolean root)
            throws IOException {
        String s = root ? DebugLog.rootRun(command, max) : DebugLog.appRun(command, max);
        text(out, name, s == null ? "did not run: " + command + "\n" : s);
    }

    private static void hostCrashes(ZipOutputStream out, Context c) throws IOException {
        File[] files = DebugLog.dir(c).listFiles((d, n) -> n.startsWith("crash-host-") && n.endsWith(".txt"));
        if (files == null) return;
        Arrays.sort(files, (x, y) -> Long.compare(y.lastModified(), x.lastModified()));
        for (File f : files) tail(out, "logs/" + f.getName(), f, CRASH_TAIL);
    }

    private static void guestCrashes(ZipOutputStream out, File home) throws IOException {
        StringBuilder s = new StringBuilder();
        try {
            for (AppCrashes.Entry e : AppCrashes.read(new File(home, "ikernel.log")))
                s.append(e.extension ? "extension " : "app ").append(e.process).append(' ')
                        .append(e.signal).append(" x").append(e.count).append('\n');
        } catch (IOException e) {
            s.append("cannot read ikernel.log: ").append(e).append('\n');
        }
        text(out, "guest-crashes.txt", s.length() == 0 ? "(none)\n" : s.toString());
    }

    /**
     * What files/ holds, one level down: which debugging files are there, how big things are,
     * and when each file was last written. A log is not always this boot's: gpu-probe.log is
     * written by the first-run guide alone, so after an update it is still the older version's.
     */
    private static String listing(File home) {
        StringBuilder s = new StringBuilder("files/:\n");
        File[] files = home.listFiles();
        if (files == null) return s.append("  (cannot list)\n").toString();
        Arrays.sort(files);
        SimpleDateFormat time = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT);
        for (File f : files)
            s.append("  ").append(f.getName()).append(f.isDirectory() ? "/"
                    : "  " + f.length() + " bytes  " + time.format(new Date(f.lastModified()))).append('\n');
        return s.toString();
    }

    private static void text(ZipOutputStream out, String name, String text) throws IOException {
        out.putNextEntry(new ZipEntry(name));
        out.write(text.getBytes("UTF-8"));
        out.closeEntry();
    }

    /** A file's last bytes, with a line that says what was left out. */
    private static void tail(ZipOutputStream out, String name, File f, long max) throws IOException {
        if (!f.isFile()) return;
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            long len = r.length(), from = Math.max(0, len - max);
            out.putNextEntry(new ZipEntry(name));
            if (from > 0) out.write(("[the first " + from + " of " + len + " bytes are left out]\n").getBytes("UTF-8"));
            r.seek(from);
            if (from > 0) while (r.getFilePointer() < len && r.read() != '\n') { }  // from a line's start
            byte[] buf = new byte[64 << 10];
            for (int n; (n = r.read(buf)) > 0; ) out.write(buf, 0, n);
            out.closeEntry();
        } catch (IOException e) {
            out.closeEntry();  // (one unreadable file does not spoil the rest)
        }
    }

    /** This app's own log lines (an app reads no one else's), the last LOGCAT_TAIL bytes of them. */
    private static void logcat(ZipOutputStream out) throws IOException {
        Process p;
        try {
            p = new ProcessBuilder("logcat", "-d", "-v", "threadtime").redirectErrorStream(true).start();
        } catch (IOException e) {
            text(out, "logcat.txt", "logcat did not start: " + e + "\n");
            return;
        }
        // Read it all, keeping the end: a ring of LOGCAT_TAIL bytes.
        byte[] ring = new byte[(int) LOGCAT_TAIL];
        long total = 0;
        try (InputStream in = p.getInputStream()) {
            byte[] buf = new byte[64 << 10];
            for (int n; (n = in.read(buf)) > 0; total += n)
                for (int i = 0; i < n; ) {
                    int at = (int) ((total + i) % ring.length), k = Math.min(n - i, ring.length - at);
                    System.arraycopy(buf, i, ring, at, k);
                    i += k;
                }
        } finally {
            p.destroy();
        }
        out.putNextEntry(new ZipEntry("logcat.txt"));
        if (total <= ring.length) out.write(ring, 0, (int) total);
        else {
            int at = (int) (total % ring.length);
            out.write(ring, at, ring.length - at);
            out.write(ring, 0, at);
        }
        out.closeEntry();
    }

    /** The newest of iOS's crash reports in a directory. */
    private static void crashReports(ZipOutputStream out, File dir) throws IOException {
        File[] files = dir.listFiles(File::isFile);
        if (files == null || files.length == 0) return;
        Arrays.sort(files, (x, y) -> Long.compare(y.lastModified(), x.lastModified()));
        String prefix = "crash/" + dir.getParentFile().getParentFile().getParentFile().getName() + "/";  // mobile/, root/
        for (int i = 0; i < Math.min(files.length, CRASH_REPORTS); i++)
            tail(out, prefix + files[i].getName(), files[i], CRASH_TAIL);
    }
}
