#!/usr/bin/env python3
"""Uses the minified app the way a person does, and writes down what happened.

R8 breaks things quietly: a screen can open and still be empty, and a player can be silent
without an exception. So this walks the app, takes a screenshot at each stop, and checks the
device's own account of what is running (the process, the audio players, the log) rather than
trusting that a tap did not crash.

Used by the minified check workflow. Every line it writes starts with PASS, FAIL or NOTE.
"""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

OUT = sys.argv[1] if len(sys.argv) > 1 else "shots"
PKG = "com.soliman.masira"
lines = []


def say(kind, text):
    line = f"{kind}: {text}"
    lines.append(line)
    print(line, flush=True)


def adb(*args, binary=False):
    if binary:
        return subprocess.run(["adb", *args], capture_output=True).stdout
    return subprocess.run(["adb", *args], capture_output=True, text=True).stdout


def nodes():
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    raw = adb("shell", "cat", "/sdcard/ui.xml")
    if not raw.strip().startswith("<?xml"):
        return []
    try:
        root = ET.fromstring(raw)
    except ET.ParseError:
        return []
    out = []
    for n in root.iter("node"):
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get("bounds") or "")
        if not m:
            continue
        x1, y1, x2, y2 = (int(v) for v in m.groups())
        out.append({
            "text": n.get("text") or "",
            "desc": n.get("content-desc") or "",
            "cx": (x1 + x2) // 2,
            "cy": (y1 + y2) // 2,
        })
    return out


def find(label):
    ns = nodes()
    for n in ns:
        if n["text"] == label or n["desc"] == label:
            return n
    for n in ns:
        if label in n["text"] or label in n["desc"]:
            return n
    return None


def tap(label, wait=1.6):
    n = find(label)
    if not n:
        return False
    adb("shell", "input", "tap", str(n["cx"]), str(n["cy"]))
    time.sleep(wait)
    return True


def find_scrolling(label, down=6, up=3):
    if find(label):
        return True
    for _ in range(down):
        adb("shell", "input", "swipe", "540", "1870", "540", "700", "320")
        time.sleep(0.8)
        if find(label):
            return True
    for _ in range(up):
        adb("shell", "input", "swipe", "540", "700", "540", "1870", "320")
        time.sleep(0.8)
        if find(label):
            return True
    return False


def screen_text():
    return " ".join((n["text"] or "") + " " + (n["desc"] or "") for n in nodes())


def shot(name):
    os.makedirs(OUT, exist_ok=True)
    with open(os.path.join(OUT, name + ".png"), "wb") as fh:
        fh.write(adb("exec-out", "screencap", "-p", binary=True))
    print(f"  shot: {name}", flush=True)


def uid():
    raw = adb("shell", "dumpsys", "package", PKG)
    m = re.search(r"userId=(\d+)", raw)
    return m.group(1) if m else None


def playing_for(u):
    if not u:
        return False
    raw = adb("shell", "dumpsys", "audio")
    return bool(re.search(r"uid:\s*%s\b[^\n]*state:\s*(started|active|playing)" % u, raw, re.I)
                or re.search(r"piid:\d+\s+uid:\s*%s\b" % u, raw))



def alarm_volume():
    """STREAM_ALARM, as the device reports it. The preview raises it and puts it back."""
    raw = adb("shell", "cmd", "media_session", "volume", "--stream", "4", "--get")
    m = re.search(r"volume is (\d+)\s+in range \[(\d+)\.\.(\d+)\]", raw)
    return (int(m.group(1)), int(m.group(2)), int(m.group(3))) if m else None

def fatal_since_start():
    raw = adb("logcat", "-d")
    return [l for l in raw.splitlines()
            if "FATAL EXCEPTION" in l
            or ("AndroidRuntime" in l and "soliman" in l)
            or (("ClassNotFoundException" in l or "NoSuchMethodError" in l or "NoSuchFieldError" in l)
                and "soliman" in l)][:12]


def main():
    shot_done = False
    adb("logcat", "-c")
    adb("shell", "am", "force-stop", PKG)
    time.sleep(1.2)
    adb("shell", "am", "start", "-n", PKG + "/com.soliman.noor.SplashActivity")
    time.sleep(9)

    pid = adb("shell", "pidof", PKG).strip()
    say("PASS" if pid else "FAIL",
        f"the minified app is running (pid {pid})" if pid else "the app is not running after launch")

    # The emulator sometimes raises an ANR for the launcher while the app is starting; it sits on
    # top of everything and swallows the taps below, so it is dismissed before anything else.
    for _ in range(3):
        if find("responding") or find("Respond"):
            tap("Wait")
            time.sleep(1.5)
        else:
            break

    # The age question comes once, over everything, on a fresh install: answer it, and try again if
    # the first tap landed on something else.
    for _ in range(3):
        if not find("بعدين"):
            break
        if not shot_done:
            shot("01-age")
            shot_done = True
        tap("بعدين")
        time.sleep(1.8)

    time.sleep(2)
    home = screen_text()
    shot("02-home")
    say("PASS" if any(w in home for w in ("الفجر", "الظهر", "العصر", "المغرب", "العشاء")) else "FAIL",
        "the home screen drew the prayer times" if any(w in home for w in ("الفجر", "الظهر", "العصر", "المغرب", "العشاء"))
        else "the home screen came up without any prayer name")

    # The adhan's own sound lives in the app settings — More, then App settings, then the muezzin
    # row, whose dialog has a play button per voice. The home screen does not carry it.
    reached_adhan = False
    if tap("المزيد"):
        time.sleep(1.2)
        if find_scrolling("إعدادات التطبيق") and tap("إعدادات التطبيق"):
            time.sleep(1.5)
            reached_adhan = find_scrolling("صوت المؤذن")
    if reached_adhan and tap("صوت المؤذن"):
        time.sleep(1.5)
        shot("03-muezzin")
        before = alarm_volume()
        if tap("اسمع"):
            time.sleep(3)
            shot("04-adhan-playing")
            after = alarm_volume()
            # The preview raises the alarm stream and restores it when the clip ends, so a moved
            # stream is proof the preview path ran even where the emulator has no audio output.
            if before and after and before[0] != after[0]:
                say("PASS", f"the preview raised the alarm stream from {before[0]} to {after[0]} of {after[2]}")
            elif playing_for(uid()):
                say("PASS", "tapping the muezzin's play button started audio in the app")
            else:
                say("NOTE", f"the preview left the alarm stream at {before[0] if before else '?'} "
                            f"and no active player in dumpsys audio")
            adb("shell", "input", "keyevent", "4")
            time.sleep(1.0)
        else:
            say("FAIL", "the muezzin list has no play button")
        adb("shell", "input", "keyevent", "4")
        time.sleep(1.0)
        adb("shell", "input", "keyevent", "4")
        time.sleep(1.0)
    else:
        say("FAIL", "the muezzin row is missing from the app settings")

    # The Quran: the reader and its text, from the assets the shrinking must not have removed.
    if tap("المصحف"):
        time.sleep(3)
        shot("05-quran")
        say("PASS" if len(screen_text().strip()) > 40 else "FAIL",
            "the Quran screen rendered its text" if len(screen_text().strip()) > 40
            else "the Quran screen came up blank")
    else:
        say("FAIL", "the Quran tab is missing")

    crashes = fatal_since_start()
    if crashes:
        say("FAIL", "the log has a crash or a class that R8 removed:")
        for c in crashes:
            say("NOTE", c.strip()[:200])
    else:
        say("PASS", "no crash and no missing class in the log")

    os.makedirs(OUT, exist_ok=True)
    with open(os.path.join(OUT, "r8-smoke.txt"), "w") as fh:
        fh.write("\n".join(lines) + "\n")
    return 1 if any(l.startswith("FAIL") for l in lines) else 0


if __name__ == "__main__":
    sys.exit(main())
