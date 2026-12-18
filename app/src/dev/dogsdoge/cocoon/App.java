// Modified for the Cocoon fork (RMX3562), 2026-12-16.
// SPDX-License-Identifier: GPL-3.0-or-later

package dev.dogsdoge.cocoon;

import android.app.Application;
import android.content.Context;
import android.content.res.Resources;

/**
 * The process: the debug log's uncaught handler is in place before any screen, the
 * application context carries the language chosen in Settings (AppLanguage) and the
 * optional privilege backend listener starts without blocking startup. The resources are
 * looked up on each call so a new choice applies without restarting the process.
 */
public final class App extends Application {
    private volatile String localizedTag = "";
    private volatile Context localized;

    @Override
    public void onCreate() {
        super.onCreate();
        DebugLog.init(this);
        HostPrivilege.init(this);
    }

    @Override
    public Resources getResources() {
        String tag = AppLanguage.saved(this);
        if (tag.isEmpty()) return super.getResources();
        Context c = localized;
        if (c == null || !tag.equals(localizedTag)) {
            synchronized (this) {
                if (localized == null || !tag.equals(localizedTag)) {
                    localized = AppLanguage.wrap(getBaseContext(), tag);
                    localizedTag = tag;
                }
                c = localized;
            }
        }
        return c.getResources();
    }
}
