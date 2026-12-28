# Bluetooth test

A small Android app (Android 10 or newer) that measures both kinds of Bluetooth between two phones: Low Energy and classic. Press Start on both; they find each other, measure, and show the same result with Share. It is a test tool, not a part of Anthorum and not an extension. It has no internet permission.

It measures, with the screens on and with them off: the time to find the other phone, the time to connect, a page of text (3 kB) and the speed for a picture. The picture time is worked out for 2 MB from up to ten seconds of sending each way.

- `app/`: the app. `Bench.kt` runs the test, `Report.kt` writes the result.
- `test/`: presses through the app on emulators. Two emulators hear each other over a made-up radio, so this checks the steps, not the speeds.
- `.github/workflows/bluetooth-test.yml`: builds, tests, and publishes a pre-release when the commit message has `[publish test app]`.

Parts come from [BtBench](https://github.com/google/bumble/tree/main/extras/android/BtBench) (Google, Apache License 2.0, `LICENSE`): the sockets, the connection and the advertising. Changed files say so at the top.
