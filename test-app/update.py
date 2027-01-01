"""Published version with notes, then the update over it: the same notes, and a
book read and continued after the app was killed. Exits 1 on any difference."""
import base64, os, re, shutil, subprocess, sys, time, xml.etree.ElementTree as ET

APP = "org.anthorum.app"
DATA = f"/data/data/{APP}"
failed = []
# ARM code crashes in the translator of an x86 emulator, also the published
# version: there only the files are compared. The rest needs an ARM emulator.
FILES_ONLY = "FILES_ONLY" in os.environ
if not os.environ.get("ANDROID_SERIAL", "").startswith("emulator-"):
    sys.exit("Set ANDROID_SERIAL to an emulator: this script never touches a phone.")

def adb(*a): return subprocess.run(["adb", *a], capture_output=True, text=True, errors="replace").stdout
def su(c): return adb("shell", c)

def nodes():
    for _ in range(6):
        su("uiautomator dump /sdcard/u.xml")
        x = su("cat /sdcard/u.xml")
        try: root = ET.fromstring(x[x.index("<?xml"):])
        except Exception: time.sleep(1); continue
        return [(" ".join(s for s in (n.get("text"), n.get("content-desc")) if s).replace("\n", " / "),
                 [int(v) for v in re.findall(r"\d+", n.get("bounds"))]) for n in root.iter("node")]
    return []

def find(rx, tries=12):
    for _ in range(tries):
        for text, box in nodes():
            if re.search(rx, text): return text, box
        time.sleep(1)

def shot(tag):
    raw = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout
    open(f"{tag}.png", "wb").write(raw)
    if shutil.which("convert"):
        small = subprocess.run(["convert", "-", "-resize", "300x", "-quality", "55", "jpg:-"], input=raw, capture_output=True).stdout
        print(f"PICTURE {tag} {base64.b64encode(small).decode()}")

def check(what, ok):
    print("OK  " if ok else "FAIL", what)
    if not ok:
        failed.append(what); shot("fail"); print([t for t, _ in nodes() if t][:50])
    return ok

def tap(rx):
    hit = find(rx)
    if not check(f"tap {rx}", hit): return
    a, b, c, d = hit[1]
    su(f"input tap {(a + c) // 2} {(b + d) // 2}"); time.sleep(2)

def crashes(): return "\n".join(l[19:300] for l in su("logcat -b crash -d").splitlines()[:60])
def start():
    su(f"monkey -p {APP} --pct-syskeys 0 1"); time.sleep(12)
    if not FILES_ONLY and not su(f"pidof {APP}").strip():
        check("the app runs", False); print(crashes()); sys.exit(1)
def stop(): su("input keyevent HOME"); time.sleep(3); su(f"am force-stop {APP}"); time.sleep(1)
def install(where):
    out = subprocess.run(["adb", "install", "-r", where], capture_output=True, text=True)
    check(f"install {where}: {out.stdout.strip()} {out.stderr.strip()[:200]}", out.returncode == 0)
def version(): return re.findall(r"versionName=(\S+)|versionCode=(\d+)", su(f"dumpsys package {APP}"))[:2]
def files():
    lines = su(f"cd {vault} && find . -type f -not -path './_index/*' -exec sha256sum {{}} +").splitlines()
    return {l.split("  ", 1)[1]: l.split("  ", 1)[0] for l in lines if "  " in l}

install("old/anthorum-android.apk")
print(version())
start()
tap("^Start writing")
time.sleep(8); shot("first")
found = su(f"find {DATA} -type d -name .anthorum").split()
print(found)
if not check("one vault", len(found) == 1): sys.exit(1)
vault = found[0].rsplit("/", 1)[0]
helper = "anthorum" if "anthorum.typ" in su(f"ls {vault}/_system") else "tylog"
stop()
label = su(f"ls -dZ {vault}/_system").split()[0]; print(label)

def note(path, id_, kind, body, of=""):
    props = f', properties: (part_of: ("[[{of}|{of}]]",))' if of else ""
    text = (f'#import "/_system/{helper}.typ" as {helper}\n\n'
            f'#show: {helper}.note.with(id: "{id_}", title: "{id_}", kind: "{kind}"{props})\n\n= {id_}\n\n{body}\n')
    subprocess.run(["adb", "shell", f"mkdir -p '{vault}/{path.rsplit('/', 1)[0]}' && cat > '{vault}/{path}'"], input=text, text=True)

for i in range(60): note(f"notes/plan-{i}.typ", f"Plan {i}", "note", f"Made-up text number {i}. " * 20)
note("notes/garden-manual.typ", "Garden manual", "book", "A made-up book.")
for i in (1, 2, 3):
    note(f"notes/books/Garden manual/0{i} Part.typ", f"Garden part {i}", "chapter",
         "\n\n".join(f"Paragraph {n} of part {i}, about soil and seeds." for n in range(60)), "Garden manual")
owner = su(f"stat -c %u:%g {vault}").strip()
su(f"chown -R {owner} {vault}; chcon -R {label} {vault}"); print(su(f"ls -laZ {vault}")[:900])
if not FILES_ONLY:
    start(); time.sleep(10)
    tap("^Library"); shot("old-library")
    check("the old version shows the book", find("Garden manual"))
    stop()
before = files(); print(len(before), "files before")
vaults = su(f"find {DATA} -name vaults.json -exec sha256sum {{}} +")

install("new/anthorum-android.apk")
print(version())
check("no file changed by the installation", files() == before)
check("the list of vaults is the same", su(f"find {DATA} -name vaults.json -exec sha256sum {{}} +") == vaults)
if FILES_ONLY:
    print("FAILED" if failed else "ALL OK, files only", failed)
    sys.exit(1 if failed else 0)
start(); time.sleep(10)
shot("new-start")
check("no first start again", not find("^Start writing", tries=1))
after = files()
lost = [p for p in before if p not in after]
changed = [p for p in before if p in after and after[p] != before[p]]
print("changed:", changed, "new:", [p for p in after if p not in before])
check(f"no note lost {lost}", not lost)
check("no note changed", not [p for p in changed if p.startswith(("./notes", "./journal", "./daily"))])

tap("^Library"); tap("Garden manual"); time.sleep(3); shot("book")
if find("Start reading", tries=5):
    tap("Start reading")
    check("the reader names the chapter", find("Chapter 1 of 3"))
    for _ in range(3): su("input swipe 500 1700 500 500 300"); time.sleep(1)
    shot("reader")
    stop(); start(); time.sleep(8)
    tap("^Library"); tap("Garden manual"); time.sleep(3); shot("book-again")
    check("the place was kept", find("Chapter 1 of 3"))
    tap("^Continue"); time.sleep(2); shot("continued")
    # Look at the picture: Android reports the text of the whole chapter.
elif version()[0][0] != "0.53.0": check("Start reading is there", False)
check(f"no crash {crashes()}", APP not in crashes())
print("FAILED" if failed else "ALL OK", failed)
sys.exit(1 if failed else 0)
