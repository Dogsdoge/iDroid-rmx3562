// Modified for the Cocoon fork (RMX3562), 2026-12-14.
// SPDX-License-Identifier: GPL-3.0-or-later

package dev.dogsdoge.cocoon;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorManager;

/**
 * The optional host interfaces this app can offer the guest. The bits and the version are the
 * wire contract in kernel/hostlink.h; ikernel publishes the same mask to iOS as
 * kern.idroid.interfaces.{version,supported,available}. A bit marked here as implemented but
 * not available is a host that lacks the hardware or the permission.
 */
final class HostInterfaces {
    static final int VERSION = 1;
    static final int MOTION = 1;
    static final int AMBIENT_LIGHT = 1 << 1;
    static final int PROXIMITY = 1 << 2;
    static final int BAROMETER = 1 << 3;
    static final int STEP_COUNTER = 1 << 4;
    static final int MICROPHONE = 1 << 5;
    static final int LOCATION = 1 << 6;
    static final int WIFI = 1 << 7;
    static final int CELLULAR = 1 << 8;
    static final int BLUETOOTH = 1 << 9;
    static final int NFC = 1 << 10;
    static final int NOTIFICATIONS = 1 << 11;
    static final int PHOTOS = 1 << 12;
    static final int CAMERA_VIDEO = 1 << 13;
    static final int ROOT_INFO = 1 << 14;

    static final class Entry {
        final int bit, label;
        final boolean implemented;

        Entry(int bit, int label, boolean implemented) {
            this.bit = bit;
            this.label = label;
            this.implemented = implemented;
        }
    }

    private static final Entry[] ENTRIES = {
            new Entry(MOTION, R.string.interface_motion, true),
            new Entry(AMBIENT_LIGHT, R.string.interface_light, false),
            new Entry(PROXIMITY, R.string.interface_proximity, false),
            new Entry(BAROMETER, R.string.interface_barometer, false),
            new Entry(STEP_COUNTER, R.string.interface_step, false),
            new Entry(MICROPHONE, R.string.interface_microphone, false),
            new Entry(LOCATION, R.string.interface_location, false),
            new Entry(WIFI, R.string.interface_wifi, false),
            new Entry(CELLULAR, R.string.interface_cellular, false),
            new Entry(BLUETOOTH, R.string.interface_bluetooth, false),
            new Entry(NFC, R.string.interface_nfc, false),
            new Entry(NOTIFICATIONS, R.string.interface_notifications, false),
            new Entry(PHOTOS, R.string.interface_photos, false),
            new Entry(CAMERA_VIDEO, R.string.interface_camera_video, false),
            new Entry(ROOT_INFO, R.string.interface_root_info, false),
    };

    private HostInterfaces() { }

    static Entry[] entries() {
        return ENTRIES;
    }

    static int supported() {
        int mask = 0;
        for (Entry e : ENTRIES) if (e.implemented) mask |= e.bit;
        return mask;
    }

    static int available(Context c) {
        int mask = 0;
        SensorManager sensors = c.getSystemService(SensorManager.class);
        if (sensors != null && (sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null
                || sensors.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null)) mask |= MOTION;
        return mask & supported();
    }

    static int status(Context c, Entry e) {
        if (!e.implemented) return R.string.interface_planned;
        return (available(c) & e.bit) != 0 ? R.string.interface_available : R.string.interface_unavailable;
    }
}
