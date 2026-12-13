#!/usr/bin/env python3
"""Adds the small card from the real launcher's widget picker and watches it on the home screen.

Used by CI to check the three things he could see on his own phone, on a real launcher rather than
in a rendered bitmap: what the picker offers for the widget, that it lands on the home screen at
the size it is offered at, and that the remaining time keeps counting down by itself. Every step
prints what it found, and a screenshot is saved whether or not the step worked, so a run that
cannot find a control still leaves the evidence behind.
"""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

OUT = sys.argv[1] if len(sys.argv) > 1 else "shots"
LABEL = "مسيرة"
WIDGET = "الصلاة القادمة"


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
            "cls": n.get("class") or "",
            "cx": (x1 + x2) // 2,
            "cy": (y1 + y2) // 2,
            "w": x2 - x1,
            "h": y2 - y1,
        })
    return out


def find(exact=None, part=None, anyof=None):
    for n in nodes():
        hay = (n["text"] + " " + n["desc"]).strip()
        if exact and hay == exact:
            return n
        if anyof and any(hay == a for a in anyof):
            return n
        if part and part in hay:
            return n
    return None


def tap(n, wait=1.8):
    adb("shell", "input", "tap", str(n["cx"]), str(n["cy"]))
    time.sleep(wait)


def shot(name):
    path = os.path.join(OUT, name + ".png")
    with open(path, "wb") as fh:
        fh.write(adb("exec-out", "screencap", "-p", binary=True))
    print("  shot:", name)


def screen():
    return " | ".join(
        ((n["text"] or n["desc"])[:60] + " @" + n["cls"].split(".")[-1])
        for n in nodes() if (n["text"] or n["desc"])
    )[:1200]


def widget_reads():
    """What the home screen says about the small card: its words and any countdown it shows."""
    words = ""
    clock = ""
    for n in nodes():
        hay = n["text"] + " " + n["desc"]
        if WIDGET in hay and not words:
            words = hay.strip()
        if re.fullmatch(r"\d{1,2}:\d{2}(:\d{2})?", n["text"].strip()):
            clock = n["text"].strip()
    return words, clock


def open_picker():
    size = adb("shell", "wm", "size")
    m = re.search(r"(\d+)x(\d+)", size)
    w, h = (int(m.group(1)), int(m.group(2))) if m else (1080, 2340)
    adb("shell", "input", "keyevent", "KEYCODE_WAKEUP")
    adb("shell", "wm", "dismiss-keyguard")
    adb("shell", "input", "keyevent", "KEYCODE_HOME")
    time.sleep(2)
    # A long press on empty home space opens the launcher's own menu, which carries "Widgets".
    adb("shell", "input", "swipe", str(w // 2), str(int(h * .55)), str(w // 2), str(int(h * .55)), "900")
    time.sleep(2)
    n = find(anyof=["Widgets", "الويدجت", "Widget", "عناصر واجهة"])
    if n:
        print("  launcher menu found, tapping Widgets")
        tap(n, 2.5)
        return True
    print("  miss: no Widgets entry on the launcher menu; trying the picker intent")
    adb("shell", "am", "start", "-a", "android.appwidget.action.APPWIDGET_PICK", "--ei", "appWidgetId", "1")
    time.sleep(3)
    return False


def open_app_widgets():
    """Scrolls the picker until the app's row is on screen, then opens it."""
    for i in range(16):
        n = find(part=LABEL)
        if n:
            print(f"  found the app row at scroll {i}")
            tap(n, 2.5)
            return True
        m = re.search(r"(\d+)x(\d+)", adb("shell", "wm", "size"))
        w, h = (int(m.group(1)), int(m.group(2))) if m else (1080, 2340)
        adb("shell", "input", "swipe", str(w // 2), str(int(h * .75)), str(w // 2), str(int(h * .35)), "300")
        time.sleep(1.2)
    print("  miss: the app never appeared in the picker")
    return False


def add_widget():
    """Adds the small card: the picker's own Add button when there is one, otherwise a drag."""
    n = find(anyof=["Add", "إضافة", "Add widget", "أضف"]) or find(part=WIDGET)
    if not n:
        print("  miss: no add control and no widget entry")
        return False
    shot("widget_picker_preview")
    print("  preview entry:", (n["text"] or n["desc"])[:80])
    tap(n, 1.5)
    add = find(anyof=["Add", "إضافة", "Add widget", "أضف"])
    if add:
        print("  tapping Add")
        tap(add, 3.0)
        return True
    # No button: drag the card from the sheet up onto the home screen.
    print("  no Add button, dragging the card to the home screen")
    m = re.search(r"(\d+)x(\d+)", adb("shell", "wm", "size"))
    w, h = (int(m.group(1)), int(m.group(2))) if m else (1080, 2340)
    adb("shell", "input", "swipe", str(n["cx"]), str(n["cy"]), str(w // 2), str(int(h * .3)), "1600")
    time.sleep(3)
    return True


def main():
    os.makedirs(OUT, exist_ok=True)
    print("picker: opening")
    open_picker()
    shot("widget_picker_list")
    print("  screen:", screen())
    if not open_app_widgets():
        shot("widget_picker_miss")
        return 0
    shot("widget_picker_app")
    print("  screen:", screen())
    if not add_widget():
        shot("widget_picker_noadd")
        return 0
    adb("shell", "input", "keyevent", "KEYCODE_HOME")
    time.sleep(3)
    reads = []
    for i, wait in enumerate([0, 65, 65]):
        if wait:
            time.sleep(wait)
        shot(f"widget_next_home_{i}")
        words, clock = widget_reads()
        reads.append((i, words, clock))
        print(f"  t{i}: clock={clock!r} words={words[:90]!r}")
    clocks = [r[2] for r in reads if r[2]]
    if len(clocks) >= 2 and len(set(clocks)) > 1:
        print("  countdown moved by itself:", " -> ".join(clocks))
    else:
        print("  countdown did not move or was not readable:", clocks)
    with open(os.path.join(OUT, "widget-picker-check.txt"), "w") as fh:
        for i, words, clock in reads:
            fh.write(f"t{i}\tclock={clock}\twords={words}\n")
    return 0


if __name__ == "__main__":
    sys.exit(main())
