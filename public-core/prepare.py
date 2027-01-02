#!/usr/bin/env python3
"""Prepare and test the generic Project Lumos Public core. No APK or game data."""
import argparse
import hashlib
import json
import os
import re
from pathlib import Path
import shutil
import subprocess
import tempfile

HERE = Path(__file__).resolve().parent
SPEC = json.loads((HERE / "manifest.json").read_text(encoding="utf-8"))
PATCH = HERE / "core.patch"

def need(condition, message):
    if not condition:
        raise SystemExit(message)

def digest(p):
    return hashlib.sha256(p.read_bytes()).hexdigest()

def run(*cmd, cwd=None):
    subprocess.run([str(x) for x in cmd], cwd=cwd, check=True)

def read(*cmd, cwd=None):
    return subprocess.check_output([str(x) for x in cmd], cwd=cwd, text=True).strip()

def verify(root, mode):
    need(digest(PATCH) == SPEC["patch_sha256"], "Patch checksum mismatch")
    for rel, info in SPEC["files"].items():
        file = root / rel
        need(file.is_file() and not file.is_symlink(), "Missing file: " + rel)
        need(digest(file) == info[mode + "_sha256"], "Unexpected " + mode + " file: " + rel)
    print(mode.upper() + "_HASHES_PASS", len(SPEC["files"]), flush=True)

def prepare(source, out):
    need(not out.exists(), "Destination already exists; choose a new directory")
    need(read("git", "rev-parse", "HEAD", cwd=source) == SPEC["commit"], "Wrong upstream commit")
    need(not read("git", "status", "--porcelain", cwd=source), "Upstream checkout must be clean")
    verify(source, "before")
    # Separate checkout; the input working tree and all tracked files remain unchanged.
    run("git", "clone", "--local", "--no-hardlinks", "--no-checkout", source, out)
    run("git", "checkout", "--detach", SPEC["commit"], cwd=out)
    verify(out, "before")
    run("git", "apply", "--check", PATCH, cwd=out)
    run("git", "apply", PATCH, cwd=out)
    verify(out, "after")
    print("PUBLIC_CORE_PREPARED", out, flush=True)

def tests(root):
    verify(root, "after")
    cc = shutil.which(os.environ.get("CC", "cc"))
    need(cc, "Install a C compiler (cc)")
    draw = (root / "dm/gfx/vk_android/vka_draw.c").read_text()
    a = draw.index("/* Host079: virtual GPU arena")
    b = draw.index("static void tbc_reset(void)", a)
    loader = (root / "dm/host/loader.c").read_text()
    start = loader.index("/* Lumos Host078: do not launch")
    end = loader.index("// Cross-module symbol resolution:", start)
    gate = loader[start:end].strip()
    gate_test = (HERE / "tests/test_gate.c").read_text()
    a2 = gate_test.index("/* Lumos Host078: do not launch")
    b2 = gate_test.index("int main(void)", a2)
    # No stale test implementation: require exact gate source bytes modulo surrounding whitespace.
    need(gate_test[a2:b2].strip() == gate, "Switch gate test source mismatch")
    # Verify that the query harness contains the actual patched NVN query.
    nvn = (root / "dm/gfx/nvn/hle_nvn.c").read_text()
    def section(start, end):
        i = nvn.index(start)
        return nvn[i:nvn.index(end, i)]
    query = section("static const int g_devinfo[] = {", "// The NVN API version the game's own driver")
    query += section("static void nvn_api(int api[2]) {", "NVN(nvnDeviceGetImageHandle")
    query = query.replace("pthread_once(&g_api_once, api_find);", "nvn_api(g_api);")
    query = re.sub(r"\b(?:g_devinfo2?|DEVINFO_RT|g_api|nvn_api|nvnDeviceGetInteger)\b", lambda match: "new_" + match[0], query)
    need(("static int new_g_api[2];\n" + query) in (HERE / "tests/test_query.c").read_text(), "NVN query test source mismatch")
    with tempfile.TemporaryDirectory(prefix="lumos-public-tests-") as name:
        tmp = Path(name)
        (tmp / "pool.inc").write_text(draw[a:b], encoding="utf-8")
        for test in ("test_gate", "test_query", "test_pool"):
            run(cc, "-std=gnu11", "-O2", "-UNDEBUG", "-pthread", "-I", tmp,
                HERE / "tests" / (test + ".c"), "-o", tmp / test)
            run(tmp / test)
    print("PUBLIC_CORE_SYNTHETIC_TESTS_PASS", flush=True)

def build(root, ndk, out, jobs):
    verify(root, "after")
    need(not out.exists(), "Choose a new build directory")
    toolchain = ndk / "build/cmake/android.toolchain.cmake"
    need(toolchain.is_file(), "Android NDK toolchain is required (recommended version 28.2.13676358)")
    for tool in ("cmake", "ninja"):
        need(shutil.which(tool), "Missing tool: " + tool)
    need((root / "android/host/CMakeLists.txt").is_file(), "Incomplete upstream source")
    # Only the profile-independent Android ARM64 runtime; no user APK, no title,
    # no private driver, no external co-op source, no frame-generation module.
    run("cmake", "-S", root / "android/host", "-B", out, "-G", "Ninja",
        "-DCMAKE_TOOLCHAIN_FILE=" + str(toolchain),
        "-DANDROID_ABI=arm64-v8a", "-DANDROID_PLATFORM=33",
        "-DANDROID_STL=c++_shared", "-DCMAKE_BUILD_TYPE=Release",
        "-DNX_GENERIC_HOST=ON", "-DNX_LSFG=OFF",
        "-DNX_COOP_VENDOR_DIR=" + str(out / "disabled-coop"))
    run("cmake", "--build", out, "--target", "nxhost", "--parallel", str(jobs))
    library = out / "libnxhost.so"
    need(library.is_file(), "Expected generic native host not found")
    data = library.read_bytes()[:20]
    need(data[:4] == b"\x7fELF" and data[4:6] == b"\x02\x01" and
         data[16:20] == b"\x03\x00\xb7\x00", "Not an AArch64 ELF shared library")
    print("PUBLIC_CORE_BUILD_PASS", library, digest(library))
    print("NOT_AN_APK; NO_DEVICE_TEST")

def main():
    cli = argparse.ArgumentParser(description=__doc__)
    sub = cli.add_subparsers(dest="action", required=True)
    p = sub.add_parser("prepare"); p.add_argument("--source", type=Path, required=True); p.add_argument("--out", type=Path, required=True)
    p = sub.add_parser("verify"); p.add_argument("--source", type=Path, required=True); p.add_argument("--mode", choices=["before","after"], default="after")
    p = sub.add_parser("test"); p.add_argument("--source", type=Path, required=True)
    p = sub.add_parser("build"); p.add_argument("--source", type=Path, required=True); p.add_argument("--ndk", type=Path, required=True); p.add_argument("--out", type=Path, required=True); p.add_argument("--jobs", type=int, default=4)
    a = cli.parse_args()
    root = a.source.resolve()
    if a.action == "prepare": prepare(root, a.out.resolve())
    elif a.action == "verify": verify(root, a.mode)
    elif a.action == "test": tests(root)
    else:
        need(a.jobs >= 1, "jobs must be positive")
        build(root,a.ndk.resolve(),a.out.resolve(),a.jobs)

if __name__ == "__main__":
    main()
