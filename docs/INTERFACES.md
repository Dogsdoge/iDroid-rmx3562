# Host interface layer (v1)

The app and ikernel now agree on a small, stable interface contract before any optional
feature exists. A feature is added in four places, and the contract does not change:

1. a bit in `kernel/hostlink.h` / `HostInterfaces.java`;
2. the app's per-connection `IDCP` packet;
3. ikernel's `kern.idroid.interfaces.*` sysctls (already generic);
4. the guest-side data path (daemon/IOKit/framework), gated by the bits.

## Contract

`IDCP` is one 20-byte little-endian packet, sent by the app on each panel-link connection:

| offset | type | field |
|---|---|---|
| 0 | u32 | magic `0x50434449` (`'IDCP'` in the wire's little-endian order) |
| 4 | u32 | protocol version (currently 1) |
| 8 | u32 | `supported`: interfaces this app build implements |
| 12 | u32 | `available`: supported interfaces this host can supply now |
| 16 | u32 | reserved, zero |

`supported` is about code; `available` is about this phone (sensor present, permission
granted, root available). A guest uses `available` before it opens a data path and
`supported` only to tell "older app" from "no hardware".

Bits are append-only. A bit's meaning never changes; a changed meaning gets a new bit.
Unknown bits are ignored. The version changes only when the packet layout or the base
protocol changes, not when a bit is added.

## Bits

| bit | name | status in v1 |
|---|---|---|
| 0 | motion sensors (accelerometer/gyro/magnetometer/device motion) | implemented |
| 1 | ambient light | reserved |
| 2 | proximity | reserved |
| 3 | barometer | reserved |
| 4 | step counter | reserved |
| 5 | microphone | reserved |
| 6 | location (GPS) | reserved |
| 7 | Wi-Fi information | reserved |
| 8 | cellular information | reserved |
| 9 | Bluetooth | reserved |
| 10 | NFC | reserved |
| 11 | notifications | reserved |
| 12 | photos and files | reserved |
| 13 | camera video | reserved |
| 14 | root host information | reserved |

Base features that predate this contract (touch, keys, wheel, panel frame/power, battery,
torch, volume, audio out, camera stills, haptics, clipboard, DNS) do not need bits; guests
already know them from the base protocol.

## ikernel → guest

Three read-only sysctls, all `i32` (bit 31 is never set in v1):

```
kern.idroid.interfaces.version     // 0 before the first app packet
kern.idroid.interfaces.supported
kern.idroid.interfaces.available
```

Guest header: [`guest/interfaces.h`](../guest/interfaces.h) — `idroid_host_interfaces()`
reads all three. A daemon should treat a version of 0 as "the host has not said yet" and
retry on its next launch, not as an error.

## Adding an optional feature

- **App**: add a `HostInterfaces` entry, implement `available()` for it, set `implemented`
  when the data path is real, and add the host-side provider (SensorManager, Camera2,
  AudioRecord, LocationManager, WifiManager, BluetoothAdapter, ...). Root-only reads go
  through the app's root layer; the bit is set only when the read actually works.
- **Kernel**: define the data message magic next to the existing ones in `hostlink.h` and
  parse it in `touch_main`; do not extend `IDCP`. Gate any guest-visible object on the
  `available` bit so an app without the feature cannot crash a guest that asks for it.
- **Guest**: read `idroid_host_interfaces()` once per process; if the bit is clear, return
  "not supported" the way the framework expects (do not hang, do not crash).
- **Docs/tests**: add the bit row here; test with the app that has the bit clear.

## Current state

- v1 ships with the handshake, the sysctls, the app's static "Host interfaces" page, and
  the guest header. No optional data channel is open yet; every reserved bit must stay
  clear in `available`.
- The motion bit is set because the existing `IDSN`/`IDDM` path already works; it is the
  reference implementation for the next feature.
