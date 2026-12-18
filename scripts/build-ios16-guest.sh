#!/bin/sh
# SPDX-License-Identifier: GPL-3.0-or-later

# Builds iPhone X (iOS 16, arm64) guest pieces on a Linux runner with clang-20 and an
# iPhoneOS SDK: the Metal bundle (arm64, minos 16.0), the daemons and dylibs, and the
# CoreAudio HAL plugin. The official APK's are arm64e and iOS 27; iPhone X's userland is
# arm64 and this phone has no pointer authentication.
#
# Needs IOS16_SDK (the iPhoneOS SDK directory), clang-20, clang++-20, ld64.lld and ldid.
set -eu
cd "$(dirname "$0")/.."
: "${IOS16_SDK:?IOS16_SDK is the path to iPhoneOS27.2.sdk}"
CLANG=${IOS16_CLANG:-clang-20}
CLANGXX=${IOS16_CLANGXX:-clang++-20}
IOS16_MIN=16.0
RVG=${RVG_SRC:-work/src/reims-vgpu}
[ -d "$RVG/guest/bundle/src" ] || {
    echo "build-ios16-guest.sh: no $RVG (scripts/gpu-sources.sh reims-vgpu)" >&2
    exit 1
}
command -v "$CLANG" >/dev/null || { echo "build-ios16-guest.sh: no $CLANG" >&2; exit 1; }
command -v "$CLANGXX" >/dev/null || { echo "build-ios16-guest.sh: no $CLANGXX" >&2; exit 1; }
command -v ldid >/dev/null || { echo "build-ios16-guest.sh: no ldid" >&2; exit 1; }

# ---- the Metal bundle (arm64, iOS 16) ------------------------------------------------------
B=build/gpu/bundle-ios16
SRC=$B/src
OBJ=$B/obj
COMPAT=$B/compat-arm64
rm -rf "$SRC" "$OBJ" "$COMPAT" "$B/reims-graphics.bundle"
mkdir -p "$SRC" "$OBJ" "$COMPAT/IOGPU.framework"
cp -R "$RVG/guest/bundle/." "$SRC/"
mkdir -p "$B/kext"
cp -R "$RVG/guest/kext/." "$B/kext/"
python3 gpu/bundle/no-rog.py "$SRC/src/RgfxMetalDevice.mm"
python3 gpu/bundle/no-rog-air.py "$SRC/src/RgfxAirArguments.cpp"
sed 's/arm64e-ios/arm64-ios, arm64e-ios/g' gpu/bundle/compat/IOGPU.framework/IOGPU.tbd \
    > "$COMPAT/IOGPU.framework/IOGPU.tbd"

TARGET="--target=arm64-apple-ios$IOS16_MIN"
COMMON="$TARGET -isysroot $IOS16_SDK -std=c++17 -Os -Wall -Wno-unused-parameter -ferror-limit=0 -I gpu/bundle/compat -I $SRC/src -I $RVG/crates/reims-vgpu-graphics/include"
OBJC="-fobjc-arc -Wno-unguarded-availability-new -Wno-deprecated-declarations -Wno-objc-protocol-method-implementation -include gpu/bundle/compat/RgfxIOSPrefix.h -Wno-protocol -Wno-incomplete-implementation -Wno-objc-protocol-property-synthesis"
CORE="RgfxObjectModel RgfxCaps RgfxRingWriter RgfxSerializer RgfxEncoder RgfxWireLayout RgfxRegion RgfxReplyReader RgfxLibraryKey RgfxCompletionThread RgfxFunctionConstants RgfxBinaryArchiveFile RgfxAirArguments RgfxKnownPipelines RgfxSlabs RgfxIcbSlotTable RgfxLibraryStream RgfxMetallibWriter RgfxGLLowering RgfxClMode RgfxLog RgfxFilePages RgfxMemoryShadow RgfxFiles RgfxVideoDriver RgfxVideoH264 RgfxVideoH265"
fail=0
for n in $CORE; do
    "$CLANGXX" $COMMON -c "$SRC/src/$n.cpp" -o "$OBJ/$n.o" > "$OBJ/$n.log" 2>&1 ||
        { echo "FAIL $n"; tail -25 "$OBJ/$n.log"; fail=1; }
done
for src in "$SRC"/src/*.mm; do
    n=$(basename "${src%.*}")
    "$CLANGXX" $COMMON $OBJC -c "$src" -o "$OBJ/$n.o" > "$OBJ/$n.log" 2>&1 ||
        { echo "FAIL $n"; tail -25 "$OBJ/$n.log"; fail=1; }
done
[ "$fail" = 0 ] || { echo "build-ios16-guest.sh: bundle compile failures above" >&2; exit 1; }
BUNDLE=$B/reims-graphics.bundle
mkdir -p "$BUNDLE"
"$CLANGXX" $TARGET -isysroot "$IOS16_SDK" -fuse-ld=lld -nostdlib -nodefaultlibs \
    -Wl,-platform_version,ios,$IOS16_MIN,$IOS16_MIN -bundle -undefined dynamic_lookup \
    -F "$COMPAT" -framework IOGPU "$OBJ"/*.o -o "$BUNDLE/reims-graphics"
WIRE=$(sed -n 's/^#define RGFX_VERSION \([0-9][0-9]*\)$/\1/p' \
    "$RVG/crates/reims-vgpu-graphics/include/reims_graphics_wire.h")
python3 - "$SRC/Info.plist" "$BUNDLE/Info.plist" <<'PY'
import plistlib
import sys

with open(sys.argv[1], "rb") as f:
    plist = plistlib.load(f)
plist["CFBundleSupportedPlatforms"] = ["iPhoneOS"]
if "LSMinimumSystemVersion" in plist:
    plist["LSMinimumSystemVersion"] = "16.0"
with open(sys.argv[2], "wb") as f:
    plistlib.dump(plist, f)
PY
: > "$BUNDLE/wire-version-$WIRE"
echo "built $BUNDLE (wire $WIRE)"

# ---- the daemons and dylibs (arm64, iOS 16) -----------------------------------------------
D=build/guest-daemons-ios16
rm -rf "$D"
mkdir -p "$D"
FLAGS="--target=arm64-apple-ios$IOS16_MIN -isysroot $IOS16_SDK -O1 -Wall -fuse-ld=lld -Wl,-platform_version,ios,$IOS16_MIN,$IOS16_MIN"
"$CLANG" $FLAGS guest/dns/idroid-dns.c -o "$D/idroid-dns" \
    -fblocks -framework CoreFoundation -framework SystemConfiguration
"$CLANG" $FLAGS guest/installer/idroid-installd.m -o "$D/idroid-installd" \
    -fobjc-arc -fblocks -framework Foundation
"$CLANG" $FLAGS guest/location/idroid-location.m -o "$D/idroid-location" \
    -fobjc-arc -framework Foundation -framework CoreLocation -framework ExternalAccessory
"$CLANG" $FLAGS guest/maps/MapSnapshot.m -o "$D/idroid-map-snapshot.dylib" \
    -fobjc-arc -dynamiclib -install_name /usr/libexec/idroid-map-snapshot.dylib -framework Foundation
"$CLANG" $FLAGS guest/panel/Motion.m -o "$D/idroid-sensors.dylib" \
    -fobjc-arc -dynamiclib -install_name /usr/libexec/idroid-sensors.dylib \
    -framework Foundation -framework CoreLocation -framework UIKit -framework CoreMotion
ldid -Sguest/installer/entitlements.plist "$D/idroid-installd"
ldid -Sguest/dns/idroid-dns.entitlements "$D/idroid-dns"
ldid -Sguest/location/entitlements.plist "$D/idroid-location"
ldid -S "$D/idroid-map-snapshot.dylib"
ldid -S "$D/idroid-sensors.dylib"
ls -l "$D"

# ---- the CoreAudio HAL plugin (arm64, iOS 16) ---------------------------------------------
A=build/guest-audio-ios16/iDroidAudio.driver
rm -rf build/guest-audio-ios16
mkdir -p "$A"
"$CLANG" $FLAGS -bundle -framework CoreFoundation -framework CoreAudio -lobjc \
    guest/audio/idroid_audio.c -o "$A/iDroidAudio"
ldid -S "$A/iDroidAudio"
python3 - guest/audio/Info.plist "$A/Info.plist" <<'PY'
import plistlib
import sys

with open(sys.argv[1], "rb") as f:
    plist = plistlib.load(f)
plist["MinimumOSVersion"] = "16.0"
with open(sys.argv[2], "wb") as f:
    plistlib.dump(plist, f)
PY
ls -l "$A"
