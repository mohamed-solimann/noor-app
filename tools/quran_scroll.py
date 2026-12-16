#!/usr/bin/env python3
"""Record the mushaf page being scrolled in the real app.

A still cannot show whether the fold is smooth, so this opens the app, goes to المصحف, and
records the same slow drags he makes. The frames are the evidence, not a description.
"""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PKG = "com.soliman.masira"
OUT = sys.argv[1] if len(sys.argv) > 1 else "quran-scroll.mp4"


def adb(*args):
    return subprocess.run(["adb", *args], capture_output=True, text=True).stdout


def nodes():
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    raw = adb("shell", "cat", "/sdcard/ui.xml")
    if not raw.strip().startswith("<?xml"):
        return []
    out = []
    for n in ET.fromstring(raw).iter("node"):
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get("bounds") or "")
        if not m:
            continue
        x1, y1, x2, y2 = map(int, m.groups())
        out.append({
            "text": n.get("text") or "",
            "desc": n.get("content-desc") or "",
            "cx": (x1 + x2) // 2,
            "cy": (y1 + y2) // 2,
        })
    return out


def tap(label, tries=4):
    for _ in range(tries):
        for n in nodes():
            if label in n["text"] or label in n["desc"]:
                adb("shell", "input", "tap", str(n["cx"]), str(n["cy"]))
                time.sleep(1.8)
                return True
        time.sleep(1.0)
    return False


def main():
    adb("shell", "am", "force-stop", PKG)
    adb("shell", "am", "start", "-n", f"{PKG}/com.soliman.noor.SplashActivity")
    time.sleep(7)
    if not tap("المصحف"):
        raise RuntimeError("Could not open the mushaf tab")
    time.sleep(2.0)
    proc = subprocess.Popen([
        "adb", "shell", "screenrecord", "--time-limit", "20",
        "--bit-rate", "6000000", "--size", "540x1170", "/sdcard/quran-scroll.mp4",
    ])
    time.sleep(2.5)
    # Slow, finger-like drags down the surah list, then back up, so both halves of the fold show.
    for _ in range(3):
        adb("shell", "input", "swipe", "540", "1700", "540", "900", "900")
        time.sleep(1.3)
    for _ in range(2):
        adb("shell", "input", "swipe", "540", "900", "540", "1700", "900")
        time.sleep(1.3)
    proc.wait(timeout=90)
    adb("pull", "/sdcard/quran-scroll.mp4", OUT)
    print("recorded", OUT, os.path.getsize(OUT), "bytes")


main()
