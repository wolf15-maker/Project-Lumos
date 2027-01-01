#!/usr/bin/env python3
"""Extend the already applied generic-host overlay for an isolated Vulkan preview.
All edits require exact upstream anchors; no title profiles or game material.
"""
from pathlib import Path
import sys
root = Path(sys.argv[1]).resolve()

def patch(p, old, new):
    s = p.read_text()
    if s.count(old) != 1:
        raise SystemExit(f"Unexpected preview hook in {p}: {old!r}")
    p.write_text(s.replace(old, new, 1))

vk = root / "dm/gfx/vk_android/lumos013_lifecycle.c"
patch(vk, "static _Atomic uint64_t frames, advice;",
      "static _Atomic uint64_t frames, advice;\n"
      "static _Atomic uint64_t preview_starts, preview_samples, preview_valid, preview_prune, preview_spec;")
patch(vk, "int lumos013_prune_budget(int configured) {",
      "int lumos013_prune_budget(int configured) {\n"
      "    atomic_fetch_add_explicit(&preview_prune, 1, memory_order_relaxed);")
patch(vk, "void lumos013_spec_wait(void) {",
      "void lumos013_spec_wait(void) {\n"
      "    atomic_fetch_add_explicit(&preview_spec, 1, memory_order_relaxed);")
patch(vk, "        previous = current;",
      "        atomic_fetch_add_explicit(&preview_samples, 1, memory_order_relaxed);\n"
      "        if (word) atomic_fetch_add_explicit(&preview_valid, 1, memory_order_relaxed);\n"
      "        previous = current;")
patch(vk, "    created = 1;",
      "    created = 1;\n    atomic_fetch_add_explicit(&preview_starts, 1, memory_order_relaxed);")
patch(vk, "#ifdef LUMOS013_TEST",
      '__attribute__((visibility("default")))\n'
      "void lumos013_host_snapshot(uint64_t out[6]) {\n"
      "    if (!out) return;\n"
      "    out[0] = atomic_load_explicit(&preview_starts, memory_order_relaxed);\n"
      "    out[1] = atomic_load_explicit(&frames, memory_order_relaxed);\n"
      "    out[2] = atomic_load_explicit(&preview_samples, memory_order_relaxed);\n"
      "    out[3] = atomic_load_explicit(&preview_valid, memory_order_relaxed);\n"
      "    out[4] = atomic_load_explicit(&preview_prune, memory_order_relaxed);\n"
      "    out[5] = atomic_load_explicit(&preview_spec, memory_order_relaxed);\n}\n\n"
      "#ifdef LUMOS013_TEST")
m = root / "android/host/libnxhost.map"
patch(m, "    lumos013_host_stop;", "    lumos013_host_stop;\n    lumos013_host_snapshot;")
l = root / "android/app/src/main/cpp/nxlaunch.c"
patch(l, "void lumos013_host_stop(void);",
      "void lumos013_host_stop(void);\nvoid lumos013_host_snapshot(uint64_t out[6]);")
# Use the upstream launcher's own graphics selftest, not the title launch path.
patch(l, "    int r = nxhost_vk_selftest(w, frames);",
      "    (void)lumos013_host_start();\n    int r = nxhost_vk_selftest(w, frames);\n    lumos013_host_stop(); ")
s = l.read_text()
for api in ("hasSelftest", "selftestEnv", "selftest", "setSurface", "openLog"):
    assert f"Java_dev_nxnative_android_Native_{api}(" in s, f"JNI API missing: {api}"
l.write_text(s + r'''
JNIEXPORT jlongArray JNICALL Java_dev_nxnative_android_Native_hostSnapshot(JNIEnv *env, jclass cls) {
    (void)cls;
    uint64_t data[6] = {0};
    lumos013_host_snapshot(data);
    jlong values[6];
    for (int i = 0; i < 6; ++i) values[i] = (jlong)data[i];
    jlongArray report = (*env)->NewLongArray(env, 6);
    if (report) (*env)->SetLongArrayRegion(env, report, 0, 6, values);
    return report;
}
''')
print("LUMOS013_HOST_PREVIEW_OVERLAY_PASS")
