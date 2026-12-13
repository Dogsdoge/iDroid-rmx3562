// SPDX-License-Identifier: GPL-3.0-or-later

// The host interfaces the Android app offers, as ikernel publishes them. The bits and the
// version are the contract in kernel/hostlink.h. A daemon or framework that wants to use an
// interface reads the three sysctls first; a bit in `available` that is clear means the host
// cannot supply it now (no hardware, no permission, or an older app).
#pragma once

#include <stdint.h>
#include <sys/sysctl.h>
#include <sys/types.h>

#define IDROID_INTERFACES_VERSION 1

enum idroid_interface {
  IDROID_INTERFACE_MOTION = 1u << 0,
  IDROID_INTERFACE_AMBIENT_LIGHT = 1u << 1,
  IDROID_INTERFACE_PROXIMITY = 1u << 2,
  IDROID_INTERFACE_BAROMETER = 1u << 3,
  IDROID_INTERFACE_STEP_COUNTER = 1u << 4,
  IDROID_INTERFACE_MICROPHONE = 1u << 5,
  IDROID_INTERFACE_LOCATION = 1u << 6,
  IDROID_INTERFACE_WIFI = 1u << 7,
  IDROID_INTERFACE_CELLULAR = 1u << 8,
  IDROID_INTERFACE_BLUETOOTH = 1u << 9,
  IDROID_INTERFACE_NFC = 1u << 10,
  IDROID_INTERFACE_NOTIFICATIONS = 1u << 11,
  IDROID_INTERFACE_PHOTOS = 1u << 12,
  IDROID_INTERFACE_CAMERA_VIDEO = 1u << 13,
  IDROID_INTERFACE_ROOT_INFO = 1u << 14,
};

static inline int idroid_host_interfaces(uint32_t *version, uint32_t *supported,
                                         uint32_t *available) {
  size_t len = sizeof *version;
  if (sysctlbyname("kern.idroid.interfaces.version", version, &len, NULL, 0) != 0) return -1;
  len = sizeof *supported;
  if (sysctlbyname("kern.idroid.interfaces.supported", supported, &len, NULL, 0) != 0) return -1;
  len = sizeof *available;
  if (sysctlbyname("kern.idroid.interfaces.available", available, &len, NULL, 0) != 0) return -1;
  return 0;
}
