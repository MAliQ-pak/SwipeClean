import os, re, subprocess, time

PKG = "com.ali.swipeclean"
OUT = "shots/out"
os.makedirs(OUT, exist_ok=True)

def adb(*args):
    return subprocess.run(["adb", *args], capture_output=True, check=False).stdout

def sh(cmd):
    return adb("shell", cmd).decode(errors="ignore")

def shot(name):
    time.sleep(2)
    open(f"{OUT}/{name}.png", "wb").write(adb("exec-out", "screencap", "-p"))

def find(pattern):
    sh("uiautomator dump /sdcard/ui.xml")
    xml = sh("cat /sdcard/ui.xml")
    for node in re.findall(r"<node [^>]*>", xml):
        label = " ".join(re.findall(r' (?:text|content-desc)="([^"]*)"', node)).strip()
        if re.search(pattern, label, re.I):
            x1, y1, x2, y2 = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node).groups())
            return (x1 + x2) // 2, (y1 + y2) // 2
    return None

def tap(pattern):
    for _ in range(5):
        p = find(pattern)
        if p:
            sh(f"input tap {p[0]} {p[1]}")
            time.sleep(2)
            return True
        time.sleep(2)
    print("not found:", pattern)
    return False

def start():
    sh(f"am force-stop {PKG}")
    sh(f"am start -n {PKG}/.MainActivity")
    time.sleep(6)

sh("settings put global sysui_demo_allowed 1")
for extra in ["enter", "clock -e hhmm 0900", "battery -e level 100 -e plugged false",
              "notifications -e visible false", "network -e wifi show -e level 4"]:
    sh(f"am broadcast -a com.android.systemui.demo -e command {extra}")

# oldest first, so the app shows the last one on top
for name in ["receipt.jpg", "balloons.jpg", "trip.mp4", "coffee.jpg", "mountains.jpg", "sunset.jpg"]:
    folder = "Movies" if name.endswith("mp4") else "Pictures"
    adb("push", f"shots/samples/{name}", f"/sdcard/{folder}/{name}")
    sh("content call --method scan_volume --uri content://media --arg external_primary")
    time.sleep(2)

start()
shot("01_welcome")
for p in ["READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO", "READ_MEDIA_AUDIO"]:
    sh(f"pm grant {PKG} android.permission.{p}")
start()
shot("02_tutorial")
tap("Skip tutorial")
shot("03_swipe")
sh("input motionevent DOWN 540 1200")
for x in [480, 420, 360, 300]:
    sh(f"input motionevent MOVE {x} 1200")
shot("04_swiping_left")
sh("input motionevent MOVE 540 1200")
sh("input motionevent UP 540 1200")
time.sleep(2)
for _ in range(3):
    tap("^ ?Delete ?$")
shot("05_video_card")
tap("^ ?Delete ?$")
tap(r"\d+ • ")
shot("06_review")
tap("to trash")
tap("^(Allow|Move to trash|OK)$")
time.sleep(4)
shot("07_success")
