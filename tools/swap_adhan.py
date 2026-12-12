#!/usr/bin/env python3
"""Swaps one of the bundled adhan recordings for another file, and keeps the licence file in step.

The app plays six bundled recordings, in this order:

    1  adhan_1.mp3            (أذان ١ · كامل)
    2  adhan_2.mp3            (أذان ٢ · كامل)
    3  adhan_3.mp3            (أذان ٣ · كامل)
    4  adhan_4.mp3            (أذان ٤ · كامل)
    5  adhan_5.mp3            (أذان ٥ · كامل)
    6  adhan_6.mp3            (أذان ٦ · كامل)

Replacing one is a copy over the file at the same name, so no Kotlin or resource id changes: the
picker, the per-prayer choice already saved, and the alarm all keep pointing at the same slot. This
script does that copy, re-encodes when the new file's format does not match the slot, rewrites the
row in ADHAN-LICENSES.md, and renames the voice in Adhan.kt.

    python3 tools/swap_adhan.py --voice 2 --file ~/adhan.mp3 \
        --name "أذان ٢ · كامل" --title "Adhan (1:42)" \
        --author "Someone" --licence "CC0 1.0" --source https://example.org/recording

Nothing is bundled without a licence: --author, --licence and --source are required, and the script
refuses to run without them. Use --dry-run to see what it would do.
"""
import argparse
import hashlib
import os
import re
import shutil
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RAW = os.path.join(ROOT, "app", "src", "main", "res", "raw")
LICENCES = os.path.join(ROOT, "ADHAN-LICENSES.md")
ADHAN_KT = os.path.join(ROOT, "app", "src", "main", "java", "com", "soliman", "noor", "Adhan.kt")

# Slot order is the order the picker lists the bundled voices in, and part of every saved choice.
SLOTS = {
    1: "adhan_1.mp3",
    2: "adhan_2.mp3",
    3: "adhan_3.mp3",
    4: "adhan_4.mp3",
    5: "adhan_5.mp3",
    6: "adhan_6.mp3",
}


def duration(path):
    """mm:ss, from ffprobe when it is there."""
    try:
        out = subprocess.run(
            ["ffprobe", "-v", "error", "-show_entries", "format=duration",
             "-of", "default=noprint_wrappers=1:nokey=1", path],
            capture_output=True, text=True, check=True,
        ).stdout.strip()
        total = int(float(out))
        return f"{total // 60}:{total % 60:02d}"
    except Exception:
        return "?"


def encode(src, target, dry):
    """Puts src at target, re-encoding only when the container or codec does not match."""
    same = os.path.splitext(src)[1].lower() == os.path.splitext(target)[1].lower()
    if same:
        if not dry:
            shutil.copyfile(src, target)
        return False
    if dry:
        return True
    ext = os.path.splitext(target)[1].lower()
    if ext == ".ogg":
        cmd = ["ffmpeg", "-y", "-i", src, "-c:a", "libvorbis", "-q:a", "5", target]
    else:
        cmd = ["ffmpeg", "-y", "-i", src, "-c:a", "libmp3lame", "-q:a", "4", target]
    subprocess.run(cmd, check=True, capture_output=True)
    return True


def rewrite_licence_row(name, path, title, length, author, licence, source, note, dry):
    """Puts the new file's row in the table, and the licence it comes under in the notes."""
    with open(LICENCES, encoding="utf-8") as fh:
        text = fh.read()
    digest = hashlib.sha256(open(path, "rb").read()).hexdigest()
    size = os.path.getsize(path)
    row = f"| `{name}` | {title} ({length}) | {author} | {size:,} | `{digest}` |"
    pattern = re.compile(r"^\| `" + re.escape(name) + r"` \|.*$", re.MULTILINE)
    if pattern.search(text):
        text = pattern.sub(lambda _: row, text, count=1)
    else:
        print(f"  ! no table row for {name}; add this line to {LICENCES}:")
        print("   ", row)
    lines = [f"- `{name}`: {author}, {licence}, {source}."]
    if note:
        lines.append(f"- `{name}`: {note}")
    marker = "\nNotes:\n"
    if marker in text:
        text = text.replace(marker, marker + "\n" + "\n".join(lines), 1)
    else:
        text = text.rstrip() + "\n\n" + "\n".join(lines) + "\n"
    if not dry:
        with open(LICENCES, "w", encoding="utf-8") as fh:
            fh.write(text)


def rename_voice(name, resource, credit, dry):
    """Keeps the name the picker shows for this slot in step with the new recording."""
    with open(ADHAN_KT, encoding="utf-8") as fh:
        text = fh.read()
    pattern = re.compile(r'Muezzin\("[^"]*", "[^"]*", R\.raw\.' + re.escape(resource) + r'\)')
    if not pattern.search(text):
        print(f"  ! could not find the bundled voice for R.raw.{resource} in Adhan.kt")
        return
    new = f'Muezzin("{name}", "{credit}", R.raw.{resource})'
    text = pattern.sub(new, text, count=1)
    if not dry:
        with open(ADHAN_KT, "w", encoding="utf-8") as fh:
            fh.write(text)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--voice", type=int, required=True, choices=sorted(SLOTS), help="1 to 6")
    ap.add_argument("--file", required=True, help="the new recording")
    ap.add_argument("--name", required=True, help="what the picker calls it, in Arabic")
    ap.add_argument("--title", required=True, help="the recording's title for the licence table")
    ap.add_argument("--author", required=True)
    ap.add_argument("--licence", required=True)
    ap.add_argument("--source", required=True, help="the page the licence is stated on")
    ap.add_argument("--credit", default="", help="the short credit line the app shows, e.g. CC0 · Wikimedia Commons")
    ap.add_argument("--note", default="", help="anything the licence file should record about the change")
    ap.add_argument("--dry-run", action="store_true")
    args = ap.parse_args()

    target = os.path.join(RAW, SLOTS[args.voice])
    if not os.path.isfile(args.file):
        sys.exit(f"no such file: {args.file}")
    if not os.path.isfile(target):
        sys.exit(f"slot file missing: {target}")

    length = duration(args.file)
    converted = encode(args.file, target, args.dry_run)
    print(f"{'would put' if args.dry_run else 'put'} {args.file} at {target} ({length})")
    if converted:
        print(f"  re-encoded to {os.path.splitext(target)[1]}")

    note = args.note
    if converted:
        note = (note + " " if note else "") + f"Re-encoded to {os.path.splitext(target)[1][1:]} for the app."
    rewrite_licence_row(SLOTS[args.voice], target, args.title, length, args.author, args.licence,
                        args.source, note, args.dry_run)

    credit = args.credit or args.licence
    rename_voice(args.name, os.path.splitext(SLOTS[args.voice])[0], credit, args.dry_run)
    print("done; rebuild and publish")


if __name__ == "__main__":
    main()
