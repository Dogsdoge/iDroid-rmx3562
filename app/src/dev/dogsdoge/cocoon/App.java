// Modified for the Cocoon fork (RMX3562), 2026-12-14.
// SPDX-License-Identifier: GPL-3.0-or-later

package dev.dogsdoge.cocoon;

/**
 * The process: the debug log's uncaught handler is in place before any screen, so a host crash
 * leaves files/logs/crash-host-&lt;time&gt;.txt for the debug bundle.
 */
public final class App extends android.app.Application {
    @Override
    public void onCreate() {
        super.onCreate();
        DebugLog.init(this);
    }
}
