#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Archive the complete selected modified source, no user-provided APK or title data."""
from pathlib import Path
import hashlib, json, os, shutil, subprocess, tarfile, tempfile
root=Path(os.environ["GITHUB_WORKSPACE"])
tmp=Path(os.environ["RUNNER_TEMP"])
src=tmp/"lumos-upstream"
report=tmp/"lumos-host-report"
out=tmp/"lumos-community-output"
manifest=json.loads((report/"source-manifest.json").read_text())
allowed={x["path"] for x in manifest["files"]}
allowed.update({
    "dm/games/0000000000000000/game.tsv",
    "dm/gfx/vk_android/lumos013_lifecycle.c",
    "dm/gfx/vk_android/lumos013_lifecycle.h",
    "scripts/fetch_online_deps.py"
})
for file in ("nxlaunch.c","jni_strs.h","launch_log.h"):
    rel="android/app/src/main/cpp/"+file
    if (src/rel).is_file(): allowed.add(rel)
for path in allowed:
    p=Path(path)
    assert not p.is_absolute() and ".." not in p.parts
    if path.startswith("dm/games/"):
        assert path in {"dm/games/game.py","dm/games/catalog.py","dm/games/0000000000000000/game.tsv"},path
    assert (src/p).is_file(),path
with tempfile.TemporaryDirectory(dir=tmp) as d:
    stage=Path(d)/"Project-Lumos-Rust013-Community-source"
    def copy(p,dest):
        p=Path(p);dest=Path(dest)
        assert p.is_file() and not p.is_symlink(),p
        dest.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(p,dest)
    for path in sorted(allowed):copy(src/path,stage/"upstream"/path)
    crate=tmp/"lumos-lifecycle-crate"
    for p in crate.rglob("*"):
        if p.is_file():
            rel=p.relative_to(crate)
            assert "target" not in rel.parts and ".git" not in rel.parts,rel
            copy(p,stage/"rust"/rel)
    for rel in ("public-build/export_generic_source_preview.py","public-build/fixtures/diagnostic-profile.tsv",
                ".github/workflows/rust013-community.yml","public-build/host-preview/apply_preview.py"):
        copy(root/rel,stage/"project"/rel)
    for folder in ("public-build/lifecycle","public-build/community"):
        for p in (root/folder).rglob("*"):
            if p.is_file():copy(p,stage/"project"/p.relative_to(root))
    for p in (tmp/"lumos-online-archives").glob("*"):
        if p.is_file():copy(p,stage/"dependencies"/p.name)
    assert len(list((stage/"dependencies").glob("*")))==2
    # Include the installed pinned Rust standard-library source.
    sysroot=Path(subprocess.check_output(["rustc","+1.101.0","--print","sysroot"],text=True).strip())
    rustlib=sysroot/"lib/rustlib/src/rust/library"
    assert (rustlib/"std/src/lib.rs").is_file()
    shutil.copytree(rustlib,stage/"dependencies/rust-std/library",symlinks=False)
    for f in ("LICENSE-APACHE","LICENSE-MIT","COPYRIGHT"):
        copy(tmp/"lumos-community-build/stage/assets/legal/rust-std"/f,stage/"dependencies/rust-std"/f)
    for f in ("source-manifest.json","online-dependencies-sha256.txt","integrated-library-sha256.txt"):
        copy(report/f,stage/"provenance"/f)
    (stage/"BUILD.md").write_text(
        "Corresponding selected modified source for the Community APK.\n"
        "Build recipe: project/.github/workflows/rust013-community.yml (pinned upstream, fixture, dependencies, Rust and Android toolchain).\n"
        "The upstream/ and rust/ trees are the exact post-overlay compile inputs; do not apply the overlays twice.\n"
        "Dependency source archives are the exact verified archives used by the workflow.\n"
        "Project commit: "+os.environ["GITHUB_SHA"]+"\n"
        "No commercial title data, extracted APKs or secrets.\n")
    archive=out/"Project-Lumos-Rust013-Community-source.tar.gz"
    with tarfile.open(archive,"w:gz",compresslevel=6) as tar:tar.add(stage,arcname=stage.name)
with (out/"SHA256SUMS").open("a") as f:
    h=hashlib.sha256()
    with archive.open("rb") as r:
        for b in iter(lambda:r.read(1024*1024),b""):h.update(b)
    f.write(h.hexdigest()+"  "+archive.name+"\n")
print("COMMUNITY_CORRESPONDING_SOURCE_BUNDLE_PASS")
