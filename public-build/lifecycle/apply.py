#!/usr/bin/env python3
"""Apply the original lifecycle overlay to the pinned source-only CI checkout."""
from pathlib import Path
import shutil
import sys

src, crate, overlay = map(lambda p: Path(p).resolve(), sys.argv[1:4])
def replace(path, before, after):
    s = path.read_text()
    if s.count(before) != 1:
        raise SystemExit(f"Refusing unexpected source anchor: {path}: {before!r}")
    path.write_text(s.replace(before, after, 1))

vk = src / "dm/gfx/vk_android"
launcher = src / "android/app/src/main/cpp/nxlaunch.c"
for name in ("lumos013_lifecycle.h", "lumos013_lifecycle.c"):
    dest = vk / name
    if dest.exists():
        raise SystemExit(f"Refusing overwrite: {dest}")
    shutil.copy2(overlay / name, dest)
for name in ("vka_ctl.c", "vka_tex.c", "vka_pso.c"):
    # Inject after existing includes via the common, already present header.
    replace(vk / name, '#include "vka.h"', '#include "vka.h"\n#include "lumos013_lifecycle.h"')
replace(vk / "vka_ctl.c", "    snap(&g_rec[f % NREC], f);",
        "    lumos013_frame_seen();\n    snap(&g_rec[f % NREC], f);")
replace(vk / "vka_tex.c", 'VKA_ENV("DM_VK_PRUNE_MS", 0) * 1000000ull',
        'lumos013_prune_budget(VKA_ENV("DM_VK_PRUNE_MS", -1)) * 1000000ull')
replace(vk / "vka_pso.c", "static int gate_enter(int frame, int heavy) {\n    if (pso_overlap()) return -1;",
        "static int gate_enter(int frame, int heavy) {\n    if (pso_overlap()) return -1;\n    if (!frame) lumos013_spec_wait();")
replace(launcher, "int nxhost_main(int argc, char **argv);",
        "int nxhost_main(int argc, char **argv);\nint lumos013_host_start(void);\nvoid lumos013_host_stop(void);")
replace(launcher, "    int rc = nxhost_main(g_run.argc, g_run.argv);",
        "    lumos013_host_start();\n    int rc = nxhost_main(g_run.argc, g_run.argv);\n    lumos013_host_stop();")
cmake = src / "android/host/CMakeLists.txt"
replace(cmake, "  target_link_libraries(${tgt} PRIVATE vpx dav1d",
        '  if(NOT EXISTS "${LUMOS013_POLICY_LIB}")\n    message(FATAL_ERROR "Missing Rust013 policy library")\n  endif()\n'
        '  target_link_libraries(${tgt} PRIVATE "${LUMOS013_POLICY_LIB}")\n'
        '  target_link_libraries(${tgt} PRIVATE vpx dav1d')
replace(src / "android/host/libnxhost.map", "global:", "global:\n    lumos013_host_start;\n    lumos013_host_stop;")
dest = crate / "src/decision.rs"
if dest.exists(): raise SystemExit("decision.rs already exists")
shutil.copy2(overlay / "decision.rs", dest)
with (crate / "src/lib.rs").open("a") as f:
    f.write("\nmod decision;\n")
print("LUMOS013_LIFECYCLE_OVERLAY_PASS")
