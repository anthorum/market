#!/usr/bin/env bash
# Starts COUNT emulators with Android API and waits until they are ready.
# For CI (.github/workflows/bluetooth-test.yml; needs Linux with KVM).
set -euo pipefail
api=$1 count=$2
image="system-images;android-$api;google_apis;x86_64"
export ANDROID_AVD_HOME=$HOME/.android/avd
mkdir -p "$ANDROID_AVD_HOME"
sudo chmod 666 /dev/kvm
tools=$ANDROID_HOME/cmdline-tools/latest/bin
yes | "$tools/sdkmanager" --install emulator platform-tools "$image" >/dev/null || true
for n in $(seq "$count"); do
  echo no | "$tools/avdmanager" create avd --force -n "phone$n" -k "$image" -d pixel_6 >/dev/null
  port=$((5552 + n * 2))
  nohup "$ANDROID_HOME/emulator/emulator" -avd "phone$n" -port $port -no-window -no-audio -no-boot-anim \
    -no-snapshot -memory 3072 -cores $((4 / count)) -gpu swiftshader_indirect >"emulator$n.log" 2>&1 &
done
export PATH=$ANDROID_HOME/platform-tools:$PATH
[ -z "${GITHUB_PATH:-}" ] || echo "$ANDROID_HOME/platform-tools" >>"$GITHUB_PATH"
for n in $(seq "$count"); do
  serial=emulator-$((5552 + n * 2))
  timeout 600 adb -s "$serial" wait-for-device shell 'until [ "$(getprop sys.boot_completed)" = 1 ]; do sleep 2; done' || {
    tail -50 "emulator$n.log"
    exit 1
  }
  # A slow computer makes the launcher late; its "isn't responding" would cover the app.
  adb -s "$serial" shell settings put global hide_error_dialogs 1
done
# The first minute after the start is the busiest.
sleep 30
