#!/usr/bin/env python3
"""Presses through the app on emulators, as a person would.

    drive.py alone APK SERIAL          every refusal and an empty room
    drive.py pair  APK SERIAL SERIAL   two emulators run the whole test

Emulators on one computer hear each other over a made-up radio, so the pair
checks the steps and the texts. Its speeds mean nothing.
"""

import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

APP = "org.anthorum.bluetoothtest"
SHOTS = Path("shots")


class Phone:
    def __init__(self, serial, name):
        self.serial, self.name = serial, name

    def adb(self, *args, check=True, binary=False):
        done = subprocess.run(["adb", "-s", self.serial, *args], capture_output=True, timeout=120)
        if check and done.returncode:
            raise RuntimeError(f"{args}: {done.stdout!r}{done.stderr!r}")
        return done.stdout if binary else done.stdout.decode(errors="replace")

    def shell(self, command, check=True):
        return self.adb("shell", command, check=check)

    def nodes(self):
        for _ in range(5):
            self.shell("uiautomator dump /sdcard/ui.xml", check=False)
            xml = self.shell("cat /sdcard/ui.xml", check=False)
            if "<hierarchy" in xml:
                return list(ET.fromstring(xml[xml.index("<hierarchy"):]).iter("node"))
            time.sleep(1)
        return []

    def text(self):
        return "\n".join(n.get("text") for n in self.nodes() if n.get("text"))

    def wait(self, *wanted, seconds=30):
        """Waits for one of the texts and says which."""
        end = time.time() + seconds
        seen = ""
        while time.time() < end:
            seen = self.text()
            for text in wanted:
                if text in seen:
                    print(f"  {self.name}: {text!r}", flush=True)
                    return text
            # Reading the screen is heavy, and a starved made-up radio breaks off.
            time.sleep(5 if seconds > 60 else 1)
        self.shot("missing")
        raise AssertionError(f"{self.name}: none of {wanted} after {seconds} s; screen says:\n{seen}")

    def press(self, *labels, seconds=20):
        end = time.time() + seconds
        pressed = False
        while time.time() < end:
            before = self.nodes()
            if pressed and before and not any(n.get("text") in labels for n in before):
                return
            for node in before:
                if node.get("text") in labels:
                    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
                    self.shell(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
                    pressed = True
                    time.sleep(2)
                    # A busy emulator can lose a press: the screen is then the same.
                    if self.text() != "\n".join(n.get("text") for n in before if n.get("text")):
                        return
                    break
            time.sleep(1)
        self.shot("missing")
        raise AssertionError(f"{self.name}: no button {labels}; screen says:\n{self.text()}")

    def shot(self, name):
        SHOTS.mkdir(exist_ok=True)
        (SHOTS / f"{self.name}-{name}.png").write_bytes(self.adb("exec-out", "screencap", "-p", binary=True))

    def fresh(self, apk):
        self.adb("uninstall", APP, check=False)
        self.adb("install", apk)
        self.shell("svc power stayon true; settings put global window_animation_scale 0; settings put global animator_duration_scale 0; input keyevent 82", check=False)
        self.open()

    def open(self):
        self.shell(f"am start -W -n {APP}/.MainActivity")

    def start(self, button="Start", permission=True):
        self.press(button)
        if permission:
            self.press("Allow", "ALLOW")
        self.press("Allow", "ALLOW")

    def crashes(self):
        log = self.shell("logcat -d -b crash", check=False)
        assert APP not in log, f"{self.name} crashed:\n{log}"


def alone(apk, phone):
    phone.fresh(apk)
    phone.wait("How fast is Bluetooth")
    phone.shot("1-start")
    granted = phone.shell(f"dumpsys package {APP}")
    assert "android.permission.INTERNET" not in granted, "the app asks for the internet"

    print("the permission refused")
    phone.press("Start")
    phone.shot("2-permission")
    phone.press("Don’t allow", "Don't allow")
    phone.wait("Without the permission")
    phone.shot("3-refused")

    print("Bluetooth off, and the question refused")
    phone.shell("svc bluetooth disable")
    time.sleep(4)
    phone.press("Try again")
    phone.press("Allow")
    phone.shot("4-visible")
    phone.press("Deny")
    phone.wait("Bluetooth is off")
    phone.shot("5-off")

    print("Bluetooth turned on by the question; then Stop")
    phone.start("Try again", permission=False)
    phone.wait("Looking for the other phone")
    phone.shot("6-looking")
    phone.press("Stop")
    phone.wait("How fast is Bluetooth")

    print("Bluetooth turned off in the middle")
    phone.start(permission=False)
    phone.wait("Looking for the other phone")
    phone.shell("svc bluetooth disable")
    phone.wait("Bluetooth is off")

    print("nobody near")
    phone.shell("svc bluetooth enable")
    time.sleep(4)
    phone.start("Try again", permission=False)
    phone.wait("Looking for the other phone")
    phone.wait("was not found", seconds=160)
    phone.shot("7-nobody")
    phone.crashes()


def both_done(phones, *wanted, seconds):
    for phone in phones:
        phone.wait(*wanted, seconds=seconds)


def pair(apk, phones):
    for phone in phones:
        phone.fresh(apk)
    for phone in phones:
        phone.start()

    print("the whole test")
    both_done(phones, "turn both screens off", seconds=400)
    phones[0].shot("8-screens")
    for phone in phones:
        phone.shell("svc power stayon false; input keyevent 223")
    end = time.time() + 400
    while time.time() < end and any("TestService" in p.shell(f"dumpsys activity services {APP}") for p in phones):
        time.sleep(5)
    for phone in phones:
        phone.shell("input keyevent 224; input keyevent 82")
        phone.open()
    texts = []
    for phone in phones:
        phone.wait("Done")
        phone.shot("9-result")
        texts.append(phone.text())
        print(texts[-1])
        phone.crashes()
    assert texts[0] == texts[1], "the two phones show different results"
    for heading in ("Low Energy, screens on", "Classic, screens on"):
        assert heading in texts[0], heading

    print("share")
    phones[0].press("Share result")
    time.sleep(3)
    phones[0].shot("10-share")
    assert "Bluetooth test 1" in phones[0].text(), phones[0].text()
    phones[0].shell("input keyevent 4")

    print("one phone stops in the middle")
    phones[0].shell("input swipe 500 1500 500 200 200; input swipe 500 1500 500 200 200")
    phones[1].shell("input swipe 500 1500 500 200 200; input swipe 500 1500 500 200 200")
    for phone in phones:
        phone.start("Test again", permission=False)
    both_done(phones, "Measuring how fast", "classic Bluetooth", "Sending a page", seconds=120)
    phones[1].shell(f"am force-stop {APP}")
    phones[0].wait("The phones lost each other", seconds=200)
    phones[0].shot("11-lost")
    phones[0].crashes()


if __name__ == "__main__":
    kind, apk, *serials = sys.argv[1:]
    phones = [Phone(serial, f"{kind}{n}") for n, serial in enumerate(serials, 1)]
    try:
        alone(apk, phones[0]) if kind == "alone" else pair(apk, phones)
    finally:
        for phone in phones:
            log = phone.adb("logcat", "-d", "-v", "time", check=False)
            SHOTS.mkdir(exist_ok=True)
            (SHOTS / f"{phone.name}.log").write_text(log)
            ours = [l for l in log.splitlines() if re.search(r"/BluetoothTest|AndroidRuntime: |F/|Abort message|HCI.*[Tt]imeout|timed out", l)]
            print(f"--- {phone.name}: {phone.text()}\n" + "\n".join(l[:200] for l in ours[-400:]))
    print("passed")
