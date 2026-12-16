#!/usr/bin/env python3
"""Read an AAB the way a reviewer would: what is inside, what the manifest says, who signed it."""
import hashlib
import struct
import subprocess
import sys
import zipfile

PATH = sys.argv[1]

ATTR_TYPES = {0x03: "string", 0x10: "int", 0x12: "bool"}


def parse_string_pool(data, off):
    header_size, size = struct.unpack_from("<HI", data, off + 2)
    count, style_count, flags, strings_start, styles_start = struct.unpack_from("<IIIII", data, off + 8)
    utf8 = bool(flags & 0x100)
    offsets = struct.unpack_from("<%dI" % count, data, off + 28)
    base = off + strings_start
    out = []
    for o in offsets:
        p = base + o
        if utf8:
            # u16 length (chars) then u16 length (bytes), each 1 or 2 bytes depending on the high bit
            n = data[p]
            p += 2 if n & 0x80 else 1
            n = data[p]
            if n & 0x80:
                n = ((n & 0x7F) << 8) | data[p + 1]
                p += 2
            else:
                p += 1
            out.append(data[p:p + n].decode("utf-8", "replace"))
        else:
            n = struct.unpack_from("<H", data, p)[0]
            p += 2
            if n & 0x8000:
                n = ((n & 0x7FFF) << 16) | struct.unpack_from("<H", data, p)[0]
                p += 2
            out.append(data[p:p + n * 2].decode("utf-16-le", "replace"))
    return out


def parse_axml(data):
    strings = []
    elements = []
    off = 8
    total = struct.unpack_from("<I", data, 4)[0]
    while off < total:
        ctype, header_size, size = struct.unpack_from("<HHI", data, off)
        if ctype == 0x0001:
            strings = parse_string_pool(data, off)
        elif ctype == 0x0102:
            name_idx = struct.unpack_from("<I", data, off + 20)[0]
            attr_start, attr_size, attr_count = struct.unpack_from("<HHH", data, off + 24)
            attrs = {}
            for i in range(attr_count):
                a = off + 16 + attr_start + i * attr_size
                _ns, nidx, _raw = struct.unpack_from("<III", data, a)
                dtype = data[a + 15]
                dval = struct.unpack_from("<I", data, a + 16)[0]
                aname = strings[nidx] if nidx < len(strings) else "?%d" % nidx
                if dtype == 0x03:
                    value = strings[dval] if dval < len(strings) else "?"
                elif dtype == 0x12:
                    value = bool(dval)
                else:
                    value = dval
                attrs[aname] = value
            elements.append((strings[name_idx] if name_idx < len(strings) else "?", attrs))
        if size == 0:
            break
        off += size
    return elements


with zipfile.ZipFile(PATH) as z:
    names = z.namelist()
    print("entries:", len(names))
    for must in ("BundleConfig.pb", "base/manifest/AndroidManifest.xml"):
        print(" ", must, "present" if must in names else "MISSING")
    sig = [n for n in names if n.startswith("META-INF/") and n.upper().endswith((".RSA", ".DSA", ".EC"))]
    sf = [n for n in names if n.startswith("META-INF/") and n.upper().endswith(".SF")]
    print("  signature block:", sig, "digest file:", sf)
    print("  bundle files:", sum(1 for n in names if n.startswith("base/")))

    manifest = z.read("base/manifest/AndroidManifest.xml")
    for element, attrs in parse_axml(manifest):
        if element == "manifest":
            print("manifest package:", attrs.get("package"), "versionCode:", attrs.get("versionCode"),
                  "versionName:", attrs.get("versionName"), "debuggable:", attrs.get("debuggable", "absent"))
        if element == "uses-sdk":
            print("uses-sdk minSdk:", attrs.get("minSdkVersion"), "targetSdk:", attrs.get("targetSdkVersion"))
    if sig:
        raw = z.read(sig[0])
        open("/tmp/aab-cert.p7", "wb").write(raw)
        out = subprocess.run(
            ["openssl", "pkcs7", "-inform", "DER", "-in", "/tmp/aab-cert.p7", "-print_certs", "-outform", "PEM"],
            capture_output=True, text=True)
        if out.returncode == 0:
            open("/tmp/aab-cert.pem", "w").write(out.stdout)
            der = subprocess.run(
                ["openssl", "x509", "-in", "/tmp/aab-cert.pem", "-outform", "DER"],
                capture_output=True).stdout
            print("signer cert sha256:", hashlib.sha256(der).hexdigest())
            subj = subprocess.run(
                ["openssl", "x509", "-in", "/tmp/aab-cert.pem", "-noout", "-subject"],
                capture_output=True, text=True).stdout.strip()
            print("signer subject:", subj)
        else:
            print("could not read the certificate:", out.stderr.strip()[:200])
print("sha256 of the file:", hashlib.sha256(open(PATH, "rb").read()).hexdigest())
