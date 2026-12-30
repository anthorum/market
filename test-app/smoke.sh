#!/usr/bin/env bash
# Installs the test app on an emulator, starts it and checks that it stays up.
# The picture goes to the log, small (artifacts can't be read from the cloud).
set -euo pipefail
apk=$1 app=org.anthorum.app.profiletest
image="system-images;android-34;google_apis;x86_64"
export ANDROID_AVD_HOME=$HOME/.android/avd
mkdir -p "$ANDROID_AVD_HOME"
sudo chmod 666 /dev/kvm
tools=$ANDROID_HOME/cmdline-tools/latest/bin
yes | "$tools/sdkmanager" --install emulator platform-tools "$image" >/dev/null || true
echo no | "$tools/avdmanager" create avd --force -n phone -k "$image" -d pixel_6 >/dev/null
nohup "$ANDROID_HOME/emulator/emulator" -avd phone -no-window -no-audio -no-boot-anim -no-snapshot \
  -memory 4096 -cores 4 -gpu swiftshader_indirect >emulator.log 2>&1 &
export PATH=$ANDROID_HOME/platform-tools:$PATH
timeout 600 adb wait-for-device shell 'until [ "$(getprop sys.boot_completed)" = 1 ]; do sleep 2; done'
adb shell settings put global hide_error_dialogs 1
sleep 20
# The app is for ARM only; this image translates it.
adb install "$apk"
adb logcat -c
adb shell monkey -p $app 1 >/dev/null
sleep 45
sudo apt-get install -yq imagemagick >/dev/null
adb exec-out screencap -p >start.png
echo "PICTURE start $(convert start.png -resize 360x -quality 60 jpg:- | base64 -w0)"
adb logcat -d | grep -E "FATAL|flutter|anthorum" | tail -40 || true
adb shell pidof $app
