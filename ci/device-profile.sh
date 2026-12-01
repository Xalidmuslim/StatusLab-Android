#!/usr/bin/env bash
# Run only against an explicitly connected, authorized physical Android device.
# Captures raw data; no claim about FPS is inferred from display refresh alone.
set -euo pipefail
pkg=com.statuslab.app
out="${1:-device-profile-$(date +%Y%m%d-%H%M%S)}"
adb get-state >/dev/null
if [[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" == "1" ]]; then
    echo "Physical device required for performance acceptance" >&2
    exit 1
fi
adb shell pm path "$pkg" | grep -q '^package:' || { echo "Install the APK first" >&2; exit 1; }
mkdir -p "$out"
adb shell getprop ro.product.model > "$out/model.txt"
adb shell getprop ro.build.version.release > "$out/android.txt"
adb shell dumpsys display > "$out/display.txt"
adb shell dumpsys meminfo "$pkg" > "$out/memory-before.txt"
adb shell dumpsys battery > "$out/battery-before.txt"
adb shell dumpsys thermalservice > "$out/thermal-before.txt"
adb shell dumpsys gfxinfo "$pkg" reset > /dev/null
printf 'On the device: scroll the editor, pinch/compare, open history, and process a representative batch. Press Enter when finished.\n'
read -r _
adb shell dumpsys gfxinfo "$pkg" framestats > "$out/frame-stats.txt"
adb shell dumpsys meminfo "$pkg" > "$out/memory-after.txt"
adb shell dumpsys battery > "$out/battery-after.txt"
adb shell dumpsys thermalservice > "$out/thermal-after.txt"
printf 'Raw measurements saved to %s. Review frame timings and thermal state; surface/video frames require separate Perfetto measurement.\n' "$out"
