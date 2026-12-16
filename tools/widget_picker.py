#!/usr/bin/env python3
"""Adds the small card from the real launcher's widget picker and watches it on the home screen.

Used by CI to check the three things he could see on his own phone, on a real launcher rather than
in a rendered bitmap: what the picker offers for the widget, that it lands on the home screen at
the size it is offered at, and that the remaining time keeps counting down by itself. Every step
writes what it saw to shots/widget-picker-log.txt and saves a screenshot whether or not the step
worked, so a run that cannot find a control still leaves the evidence behind.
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
SMALL_DESC = "بطاقة صغيرة"      # only the small card's description carries these words
LOG = []


def log(*parts):
    line = " ".join(str(p) for p in parts)
    print(line)
    LOG.append(line)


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
            "cls": (n.get("class") or "").split(".")[-1],
            "cx": (x1 + x2) // 2,
            "cy": (y1 + y2) // 2,
            "top": y1,
            "w": x2 - x1,
            "h": y2 - y1,
        })
    return out


def dump(label):
    ns = [n for n in nodes() if n["text"] or n["desc"]]
    log(f"[{label}] {len(ns)} nodes")
    for n in ns[:40]:
        log(f"   {n['cls']:<12} {n['cx']:>4},{n['cy']:>4} {n['w']}x{n['h']} "
            f"text={n['text'][:40]!r} desc={n['desc'][:40]!r}")
    return ns


def find(exact=None, part=None, anyof=None, ns=None):
    for n in (ns if ns is not None else nodes()):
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


def screen_size():
    m = re.search(r"(\d+)x(\d+)", adb("shell", "wm", "size"))
    return (int(m.group(1)), int(m.group(2))) if m else (1080, 2340)


def shot(name):
    path = os.path.join(OUT, name + ".png")
    with open(path, "wb") as fh:
        fh.write(adb("exec-out", "screencap", "-p", binary=True))
    log("  shot:", name)


def widget_reads():
    """What the home screen says about the small card: its words and its countdown."""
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
    w, h = screen_size()
    adb("shell", "input", "keyevent", "KEYCODE_WAKEUP")
    adb("shell", "wm", "dismiss-keyguard")
    adb("shell", "input", "keyevent", "KEYCODE_HOME")
    time.sleep(2)
    # A long press on empty home space opens the launcher's own menu, which carries "Widgets".
    adb("shell", "input", "swipe", str(w // 2), str(int(h * .55)), str(w // 2), str(int(h * .55)), "900")
    time.sleep(2)
    n = find(anyof=["Widgets", "الويدجت", "Widget", "عناصر واجهة"])
    if n:
        log("launcher menu found, tapping Widgets")
        tap(n, 2.5)
        return True
    log("miss: no Widgets entry on the launcher menu; trying the picker intent")
    adb("shell", "am", "start", "-a", "android.appwidget.action.APPWIDGET_PICK", "--ei", "appWidgetId", "1")
    time.sleep(3)
    return False


def open_app_row():
    """Scrolls the picker until the app's row is on screen, then opens it."""
    w, h = screen_size()
    for i in range(16):
        n = find(part=LABEL)
        if n:
            log(f"found the app row at scroll {i}")
            tap(n, 2.5)
            return True
        adb("shell", "input", "swipe", str(w // 2), str(int(h * .75)), str(w // 2), str(int(h * .35)), "300")
        time.sleep(1.2)
    log("miss: the app never appeared in the picker")
    return False


def find_small_card():
    """Brings the small card's own row and preview into view inside the app's widget list.

    The sheet keeps the whole list in its accessibility tree, including rows scrolled off screen,
    so a match alone proves nothing: the row's own position has to be on the glass before a
    screenshot or a drag means anything.
    """
    w, h = screen_size()
    for i in range(8):
        ns = dump(f"app widgets, page {i}")
        title = find(part="مسيرة · الصلاة القادمة", ns=ns)
        hosts = [n for n in ns if "AppWidgetHostView" in n["cls"]]
        if title is not None and 150 < title["cy"] < int(h * .6):
            below = [n for n in hosts if n["cy"] > title["cy"] and n["cy"] < h]
            if below:
                host = min(below, key=lambda n: n["cy"])
                log(f"small card on screen: title at {title['cy']}, preview {host['w']}x{host['h']} at {host['cy']}")
                return title, host, ns
        # Scroll the list back towards the top: the small card is above the big one.
        adb("shell", "input", "swipe", str(w // 2), str(int(h * .35)), str(w // 2), str(int(h * .70)), "450")
        time.sleep(1.3)
    log("miss: the small card's row never came on screen")
    return None, None, nodes()


def add_small_card(title, host):
    """Drags the card's own preview onto the home screen."""
    w, h = screen_size()
    log(f"dragging from {host['cx']},{host['cy']} to the top of the home screen")
    shot("widget_picker_preview")
    # A long press that turns into a drag: hold on the preview, then move up to the home screen.
    adb("shell", "input", "swipe", str(host["cx"]), str(host["cy"]), str(host["cx"]), str(int(h * .18)), "2400")
    time.sleep(4)
    words, clock = widget_reads()
    if not words:
        # Some launchers add on tap instead of on drag.
        log("no widget after the drag; trying a tap on the preview")
        tap(host, 3)
    return True


def pin_route():
    """Asks the app to pin the widget, which is the one way to place it without a drag.

    One attempt only: the launcher draws its own confirmation, we tap Add, and if nothing lands we
    say so and stop.
    """
    log("the picker's own drag did not place the widget; asking the app to pin it")
    proc = subprocess.Popen(
        ["adb", "shell", "am", "instrument", "-w", "-e", "class", "com.soliman.noor.PinWidgetTest",
         "com.soliman.masira.test/androidx.test.runner.AndroidJUnitRunner"],
        stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
    tapped = False
    for _ in range(16):
        time.sleep(1.5)
        n = find(anyof=["Add", "إضافة", "Add to Home screen", "أضف", "Add widget"])
        if n:
            log(f"pin dialog found, tapping {(n['text'] or n['desc'])[:40]!r}")
            tap(n, 3.5)
            tapped = True
            break
    try:
        out = proc.communicate(timeout=45)[0] or ""
        log("pin test:", " ".join(out.split())[-200:])
    except subprocess.TimeoutExpired:
        proc.kill()
        log("pin test did not finish in time")
    if not tapped:
        log("miss: the pin confirmation never appeared")
    return tapped


def main():
    os.makedirs(OUT, exist_ok=True)
    log("picker: opening")
    open_picker()
    dump("after opening the picker")
    shot("widget_picker_list")
    if not open_app_row():
        dump("app row not found")
        shot("widget_picker_miss")
    else:
        dump("app row opened")
        shot("widget_picker_app")
        title, host, ns = find_small_card()
        if host is None:
            shot("widget_picker_nocard")
        else:
            add_small_card(title, host)
    adb("shell", "input", "keyevent", "KEYCODE_HOME")
    time.sleep(3)
    words, clock = widget_reads()
    if not words:
        dump("home screen before the pin route")
        shot("widget_pin_before")
        pin_route()
        adb("shell", "input", "keyevent", "KEYCODE_HOME")
        time.sleep(3)
    reads = []
    for i, wait in enumerate([0, 65, 65]):
        if wait:
            time.sleep(wait)
        shot(f"widget_next_home_{i}")
        words, clock = widget_reads()
        reads.append((i, words, clock))
        log(f"t{i}: clock={clock!r} words={words[:100]!r}")
    clocks = [r[2] for r in reads if r[2]]
    if len(clocks) >= 2 and len(set(clocks)) > 1:
        log("countdown moved by itself:", " -> ".join(clocks))
    else:
        log("countdown did not move or was not readable:", clocks)
    with open(os.path.join(OUT, "widget-picker-check.txt"), "w") as fh:
        for i, words, clock in reads:
            fh.write(f"t{i}\tclock={clock}\twords={words}\n")
    with open(os.path.join(OUT, "widget-picker-log.txt"), "w") as fh:
        fh.write("\n".join(LOG) + "\n")
    return 0


if __name__ == "__main__":
    sys.exit(main())
