#!/usr/bin/env python3
"""Walks the app on a device and saves a screenshot of every screen.

Used by CI to check layout direction (right-to-left rows, arrows on the right edge) on a real
render instead of from the source. Taps are found by matching the accessibility text of a node,
so it does not depend on pixel coordinates.
"""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

OUT = sys.argv[1] if len(sys.argv) > 1 else "shots"
PKG = "com.soliman.masira"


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
            "h": y2 - y1,
        })
    return out


def find(label, pick="first"):
    ns = nodes()
    hits = [n for n in ns if n["text"] == label or n["desc"] == label]
    if not hits:
        hits = [n for n in ns if label in n["text"] or label in n["desc"]]
    if not hits:
        return None
    if pick == "bottom":
        return max(hits, key=lambda n: n["cy"])
    return hits[0]


def tap(label, pick="first", wait=1.6):
    n = find(label, pick)
    if not n:
        print(f"  miss: {label}")
        return False
    adb("shell", "input", "tap", str(n["cx"]), str(n["cy"]))
    time.sleep(wait)
    return True


def screen_text():
    return " ".join((n["text"] or "") + " " + (n["desc"] or "") for n in nodes())


def shot(name, allow_old=False):
    path = os.path.join(OUT, name + ".png")
    with open(path, "wb") as fh:
        fh.write(adb("exec-out", "screencap", "-p", binary=True))
    print(f"  shot: {name}")
    # The app was renamed: no screen may still print the old name. المنورة is a city, not the app.
    if not allow_old:
        left = screen_text().replace("المنورة", "")
        if "نور" in left:
            raise RuntimeError(f"The old app name is still on screen: {name}")


def back(wait=1.2):
    adb("shell", "input", "keyevent", "4")
    time.sleep(wait)


def widget_picker_check():
    adb("shell", "input", "keyevent", "3")
    time.sleep(1.5)
    adb("shell", "input", "swipe", "540", "1150", "540", "1150", "900")
    time.sleep(2.0)
    if not tap("Widgets", wait=2.2):
        print("  note: the launcher offered no Widgets entry")
        return
    for _ in range(4):
        if "مسيرة" in screen_text():
            break
        adb("shell", "input", "swipe", "540", "1700", "540", "900", "300")
        time.sleep(1.0)
    found = "مسيرة" in screen_text()
    shot("00-widget-picker", allow_old=True)
    print("  widget picker lists the app as مسيرة" if found else "  note: the widget picker did not show the app name")
    adb("shell", "input", "keyevent", "3")
    time.sleep(1.2)


def launcher_check():
    adb("shell", "input", "keyevent", "3")
    time.sleep(1.5)
    adb("shell", "input", "keyevent", "284")  # open the app drawer
    time.sleep(2.5)
    found = "مسيرة" in screen_text()
    if not found:
        adb("shell", "input", "swipe", "540", "1900", "540", "500", "300")
        time.sleep(1.5)
        found = "مسيرة" in screen_text()
    shot("00-launcher-icon", allow_old=True)
    print("  launcher drawer shows the app as مسيرة" if found else "  note: the app drawer did not show the app name")
    adb("shell", "input", "keyevent", "3")
    time.sleep(1.0)


def prophet_story_check():
    # «قصص الأنبياء» sits at the top of the library now, above the books, so it is opened there.
    if not tap("المكتبة", "bottom"):
        raise RuntimeError("Could not open the library")
    for _ in range(4):
        if find("قصص الأنبياء"):
            break
        adb("shell", "input", "swipe", "540", "700", "540", "1600", "340")
        time.sleep(0.6)
    if not find("قصص الأنبياء"):
        raise RuntimeError("Missing prophet stories entry")
    shot("12-prophets-library")
    tap("قصص الأنبياء")
    if not find("نقلاً عن ويكي مصدر") or not find("آدم"):
        raise RuntimeError("Missing story list or attribution")
    shot("13-prophets-index")
    if not tap("آدم"):
        raise RuntimeError("Could not open Adam's story")
    shot("14-prophets-story")
    for _ in range(2):
        adb("shell", "input", "swipe", "550", "1850", "550", "640", "440")
        time.sleep(0.8)
    raw = adb("shell", "run-as", PKG, "cat", "shared_prefs/noor_prophet_text.xml")
    m = re.search(r'<int name="[^"]+:paragraph" value="(\d+)"', raw)
    if not m or int(m.group(1)) == 0:
        raise RuntimeError("Scroll position was not persisted")
    back()
    if not find("تابع القراءة") or not tap("آدم"):
        raise RuntimeError("Could not reopen saved story")
    after = adb("shell", "run-as", PKG, "cat", "shared_prefs/noor_prophet_text.xml")
    if m.group(0) not in after:
        raise RuntimeError("Reopened story did not retain its position")
    shot("15-prophets-resume")
    print("Prophet story list, attribution, scrolling and resume passed")


def splash_check():
    adb("shell", "am", "force-stop", PKG)
    time.sleep(1.2)
    adb("shell", "am", "start", "-n", PKG + "/com.soliman.noor.SplashActivity")
    # Cold start is slow on the emulator, so the poster is up for a while; take a few stills of
    # the launch and keep them all, so the one that shows the poster is on record.
    for i in range(8):
        time.sleep(0.4)
        shot("00-splash" if i == 0 else f"00-splash-{i}", allow_old=True)
    time.sleep(3.0)


def find_row(label, tries=5):
    """Find a settings row wherever the list happens to be: down first, then back up."""
    if find(label):
        return True
    for _ in range(tries):
        adb("shell", "input", "swipe", "540", "1870", "540", "640", "320")
        time.sleep(0.7)
        if find(label):
            return True
    for _ in range(tries + 2):
        adb("shell", "input", "swipe", "540", "640", "540", "1870", "320")
        time.sleep(0.7)
        if find(label):
            return True
    return False


def main():
    os.makedirs(OUT, exist_ok=True)
    adb("shell", "wm", "density")
    splash_check()
    # The age question comes once, over everything, on a fresh install. This run records it and
    # skips it: what follows is the app itself, and the tasmee screen asks again when the answer
    # is the thing that matters.
    if find("بعدين"):
        shot("00-age-question")
        tap("بعدين")
        time.sleep(1.2)
    shot("01-home")

    tap("المزيد", "bottom")
    shot("02-more")

    # The settings live at the bottom of المزيد, including the adhan card: scroll to them, shoot
    # them, then come back up so the taps below still find the entries.
    # The entry sits directly under the tasbih. Capture the entry and the actual settings page.
    # The entry lives under the tasbih card. Walk down for it, then back up: the page is shorter
    # than it was, and a dump taken while the list is still settling can miss it either way.
    found_settings = False
    for _ in range(6):
        if find("إعدادات التطبيق"):
            found_settings = True
            break
        adb("shell", "input", "swipe", "540", "1870", "540", "640", "320")
        time.sleep(0.9)
    if not found_settings:
        for _ in range(6):
            if find("إعدادات التطبيق"):
                found_settings = True
                break
            adb("shell", "input", "swipe", "540", "700", "540", "1870", "320")
            time.sleep(0.9)
    if not found_settings:
        raise RuntimeError("Settings entry is missing from More")
    shot("02b-more-settings-entry")
    tap("إعدادات التطبيق")
    if not find("طريقة حساب المواقيت"):
        raise RuntimeError("Settings did not open")
    shot("02c-app-settings")
    for label, dialog in [("المدينة", "اختر المدينة"), ("طريقة حساب المواقيت", "طريقة الحساب"), ("الورد اليومي", "الورد اليومي (صفحات)")]:
        if not tap(label) or not find(dialog):
            raise RuntimeError(f"Missing settings picker: {label}")
        back()
    for _ in range(5):
        if find("إعادة ضبط القراءة"):
            break
        adb("shell", "input", "swipe", "540", "1860", "540", "710", "320")
        time.sleep(0.8)
    if not find("إعادة ضبط القراءة"):
        raise RuntimeError("Reading reset is missing from Settings")
    shot("02d-reading-reset")
    # Licences and sources: the app has to name where every text, sound and font came from.
    if not find_row("التراخيص والمصادر"):
        raise RuntimeError("Licences entry is missing from Settings")
    if not tap("التراخيص والمصادر"):
        raise RuntimeError("Licences entry is missing from Settings")
    if not find("المكتبات مفتوحة المصدر") and not find("كتب المكتبة"):
        raise RuntimeError("Licences screen is missing its sources")
    shot("02g-licenses")
    for _ in range(3):
        adb("shell", "input", "swipe", "540", "1700", "540", "800", "300")
        time.sleep(0.7)
    shot("02g2-licenses-bottom")
    # Coming back from the licences screen is unreliable: go out to the app and enter Settings again
    # from المزيد, which is the same path used at the top, instead of trusting one back press.
    back()
    back()
    time.sleep(1.0)
    tap("المزيد", "bottom")
    for _ in range(5):
        if find("إعدادات التطبيق"):
            break
        adb("shell", "input", "swipe", "540", "1870", "540", "640", "320")
        time.sleep(0.8)
    if not tap("إعدادات التطبيق"):
        raise RuntimeError("Could not get back into Settings after the licences screen")
    time.sleep(0.8)
    # About: the version, the credits, and the way to write to him.
    if not find_row("عن التطبيق"):
        raise RuntimeError("About entry is missing from Settings")
    if not tap("عن التطبيق"):
        raise RuntimeError("About entry is missing from Settings")
    if not find("محمد سليمان الفقي") or not find("مجاني ولا يهدف للربح"):
        raise RuntimeError("About screen is missing the credits or the free-app line")
    shot("02e-about")
    for _ in range(3):
        if find("ساهم معنا"):
            break
        adb("shell", "input", "swipe", "540", "1700", "540", "900", "300")
        time.sleep(0.7)
    if not find("ساهم معنا"):
        raise RuntimeError("Contribute button is missing from About")
    shot("02e2-about-bottom")
    if not tap("ساهم معنا", wait=2.8):
        raise RuntimeError("Contribute button did not open")
    shot("02f-contribute", allow_old=True)
    adb("shell", "input", "keyevent", "4")
    time.sleep(1.6)
    back()
    back()
    for _ in range(3):
        adb("shell", "input", "swipe", "540", "600", "540", "1900", "260")
        time.sleep(0.8)

    if tap("المكتبة"):
        shot("03-library")
        tap("السيرة النبوية", wait=7)
        shot("04-book-reader")
        back(2)
        back()
    tap("المزيد", "bottom")
    if tap("التقويم الهجري"):
        shot("06-calendar")
        back()
    tap("المزيد", "bottom")
    if tap("التقارير"):
        shot("07-reports")
        back()

    tap("الأذكار", "bottom")
    shot("08-adhkar")
    if tap("أذكار الصباح"):
        shot("09-adhkar-section")
        back()
    # «أذكاري» is the first card, right under the day's: shoot the card and what it opens to.
    if tap("أذكاري"):
        shot("09b-adhkar-mine")
        back()
    # «واحة الاستغفار» is the card after «أذكاري» on the same page now, so it may need a scroll.
    for _ in range(3):
        if find("واحة الاستغفار"):
            break
        adb("shell", "input", "swipe", "540", "1810", "540", "1000", "340")
        time.sleep(0.6)
    if tap("واحة الاستغفار"):
        shot("05-oasis")
        back()

    tap("المصحف", "bottom")
    shot("10-mushaf-index")
    tap("اليوم", "bottom")
    tap("القبلة", "bottom", wait=2.5)
    shot("11-qibla")
    prophet_story_check()
    widget_picker_check()
    launcher_check()


if __name__ == "__main__":
    main()
