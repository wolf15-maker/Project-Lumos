#!/usr/bin/env python3
"""Remove non-runtime ELF symbols/debug data from an already validated public APK.
Never changes guest code, launcher DEX, manifest, libraries' loaded sections or assets.
The unsigned output still requires Android zip alignment and signing.
"""
import argparse
import hashlib
from pathlib import Path
import struct
import subprocess
import tempfile
import zipfile

LIBS = {"lib/arm64-v8a/" + n for n in ("libnxhost.so", "liblumosbridge.so", "libc++_shared.so")}
SOURCE_SHA = "3baef952af18c0d89dd336fb34b9fcba781cb63f98b1b00ef1f298014ff840fc"

def sha(data):
    return hashlib.sha256(data).hexdigest()

def elf_runtime(data):
    """Fingerprint all allocated sections and program headers of little-endian ELF64."""
    if data[:6] != b"\x7fELF\x02\x01":
        raise ValueError("Expected little-endian ELF64")
    e = struct.unpack_from("<16sHHIQQQIHHHHHH", data, 0)
    _, typ, machine, version, entry, phoff, shoff, flags, ehsize, phentsize, phnum, shentsize, shnum, shstr = e
    assert typ == 3 and phentsize == 56 and shentsize == 64 and 0 < shnum and shstr < shnum
    ph = tuple(struct.unpack_from("<IIQQQQQQ", data, phoff+i*phentsize) for i in range(phnum))
    sh = [struct.unpack_from("<IIQQQQIIQQ", data, shoff+i*shentsize) for i in range(shnum)]
    off, sz = sh[shstr][4:6]
    names = data[off:off+sz]
    sections = []
    for n, st, fl, addr, offset, size, link, info, align, entsz in sh:
        if not (fl & 2):  # SHF_ALLOC
            continue
        end = names.index(b"\0", n)
        name = names[n:end]
        payload = None if st == 8 else sha(data[offset:offset+size])  # SHT_NOBITS
        if st != 8:
            assert offset+size <= len(data)
        sections.append((name, st, fl, addr, size, align, entsz, payload))
    return (typ, machine, version, entry, flags, ph, tuple(sorted(sections)))

def is_signature(name):
    upper = name.upper()
    return upper.startswith("META-INF/") and (upper.endswith((".SF", ".RSA", ".DSA", ".EC")) or upper == "META-INF/MANIFEST.MF")

def main():
    p = argparse.ArgumentParser()
    p.add_argument("source", type=Path)
    p.add_argument("output", type=Path)
    p.add_argument("--strip", required=True)
    p.add_argument("--packaging-commit", required=True)
    a = p.parse_args()
    assert sha(a.source.read_bytes()) == SOURCE_SHA, "Unexpected input APK"
    assert not a.output.exists()
    with tempfile.TemporaryDirectory() as td, zipfile.ZipFile(a.source) as z, zipfile.ZipFile(a.output, "x") as out:
        assert not z.testzip()
        names = z.namelist()
        assert len(names) == len(set(names))
        assert LIBS <= set(names)
        for item in z.infolist():
            name = item.filename
            if is_signature(name): continue
            data = z.read(item)
            before = data
            if name in LIBS:
                f = Path(td)/Path(name).name
                f.write_bytes(data)
                orig = elf_runtime(data)
                assert orig[1] == 183, "Expected AArch64"
                subprocess.run([a.strip, "--strip-unneeded", str(f)], check=True)
                data = f.read_bytes()
                assert elf_runtime(data) == orig, f"Runtime ELF changed: {name}"
                assert len(data) <= len(before)
                print("ELF_RUNTIME_IDENTICAL", name, len(before), "->", len(data), "bytes", flush=True)
            info = zipfile.ZipInfo(name, item.date_time)
            info.external_attr = item.external_attr
            info.create_system = item.create_system
            info.compress_type = zipfile.ZIP_STORED if name in LIBS else item.compress_type
            out.writestr(info, data)
        out.writestr("assets/licenses/PACKAGING-SLIM.txt",
                    "Original validated public APK SHA-256: "+SOURCE_SHA+"\n"
                    "Corresponding packaging source: https://github.com/wolf15-maker/Project-Lumos/tree/"+a.packaging_commit+"\n"
                    "Only non-runtime native symbols and debug sections removed.\n")
    with zipfile.ZipFile(a.source) as z, zipfile.ZipFile(a.output) as out:
        assert not out.testzip()
        for name in z.namelist():
            if name not in LIBS and not is_signature(name):
                assert sha(z.read(name)) == sha(out.read(name)), name
        assert set(out.namelist()) == {n for n in z.namelist() if not is_signature(n)} | {"assets/licenses/PACKAGING-SLIM.txt"}
    print("UNCHANGED_MANIFEST_DEX_ASSETS_PASS")
    print("UNSIGNED_SIZE", a.output.stat().st_size)

if __name__ == "__main__":
    main()
