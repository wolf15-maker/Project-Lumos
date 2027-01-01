#!/usr/bin/env python3
"""Materialize a conservative, source-only subset of a pinned public checkout."""
import hashlib
import json
import os
from pathlib import Path, PurePosixPath
import re
import subprocess
import sys

EXPECTED = "3b3805f29b14a73b9a6439ebe146bc70f9886d0b"
PREFIXES = ("android/host/", "dm/host/", "dm/gfx/", "dm/third_party/",
            "dm/peanuts/", "dm/profile/", "dm/common/", "dm/runtime/",
            "dm/shared/", "dm/generic/")
ROOT_FILES = {"LICENSE", "COPYING", "README.md", "android/NOTICE.md",
              "android/README.md", "dm/games/game.py",
              "dm/tools/ue_cvar.py", "dm/tools/nso.py"}
TEXT_SUFFIXES = {".c", ".h", ".cc", ".cpp", ".cxx", ".hpp", ".hxx",
                 ".s", ".asm", ".inc", ".inl", ".ipp", ".def", ".map",
                 ".cmake", ".in", ".py", ".sh", ".md", ".txt", ".json",
                 ".toml", ".xml", ".mk", ".patch", ".cfg", ".ini",
                 ".glsl", ".vert", ".frag", ".comp", ".spvasm", ".cs",
                 ".csproj", ".m", ".mm", ".rs", ".awk", ".am", ".ac"}
NOTICE = re.compile(r"^(?:LICENSE|LICENCE|COPYING|NOTICE|COPYRIGHT|AUTHORS|PATENTS|README)(?:[._-].*)?$", re.I)
TITLE_ID = re.compile(r"(?i)(?<![0-9a-f])[0-9a-f]{16}(?![0-9a-f])")
PATH_RE = re.compile(r"^[A-Za-z0-9_./+@-]+$")
SKIP_PARTS = {"assets", "romfs", "roms", "saves", "save", "firmware",
              "keys", "cache", "caches", "build", "dist", "node_modules",
              "testdata", "test_data", "testvectors", "fixtures", "samples"}
# No opaque binary archives, generated shader bytes, game profile tables,
# media files, native libraries or game content get checked out.

def eligible(path: str) -> bool:
    if path in ROOT_FILES:
        return True
    if not path.startswith(PREFIXES):
        return False
    p = PurePosixPath(path)
    if any(part.lower() in SKIP_PARTS for part in p.parts):
        return False
    if TITLE_ID.search(path):
        return False
    if p.name in ("CMakeLists.txt", "Makefile", "meson.build", "meson_options.txt"):
        return True
    if NOTICE.fullmatch(p.name):
        return p.suffix.lower() in ("", ".md", ".txt", ".rst", ".license", ".mit", ".gpl", ".bsd")
    return p.suffix.lower() in TEXT_SUFFIXES

def git(root, *args, **kwargs):
    return subprocess.check_output(["git", "-C", str(root), *args], **kwargs)

def plan(root: Path):
    rev = git(root, "rev-parse", "HEAD", text=True).strip()
    if rev != EXPECTED:
        raise SystemExit("Commit upstream divergente")
    chosen = []
    ignored = 0
    for row in git(root, "ls-tree", "-r", "-z", "HEAD").split(b"\0"):
        if not row:
            continue
        meta, raw = row.split(b"\t", 1)
        mode, typ, oid = meta.decode().split()
        path = raw.decode("utf-8")
        if not eligible(path):
            ignored += 1
            continue
        if not PATH_RE.fullmatch(path) or ".." in PurePosixPath(path).parts:
            raise SystemExit("Caminho de fonte não suportado: " + path)
        if mode not in ("100644", "100755") or typ != "blob":
            raise SystemExit("Fonte não regular: " + path)
        chosen.append(path)
    if not {"LICENSE", "android/NOTICE.md", "android/host/CMakeLists.txt"} <= set(chosen):
        raise SystemExit("Faltam fontes/avisos obrigatórios")
    print(f"UPSTREAM_COMMIT={rev}\nSOURCE_PATHS_SELECTED={len(chosen)}\nPATHS_EXCLUDED={ignored}", file=sys.stderr)
    return sorted(chosen)

def verify(root: Path, expected, out: Path):
    actual = set()
    manifest = []
    for folder, dirs, files in os.walk(root, followlinks=False):
        if Path(folder) == root:
            dirs[:] = [x for x in dirs if x != ".git"]
        for d in dirs:
            if (Path(folder) / d).is_symlink():
                raise SystemExit("Diretório simbólico inesperado")
        for name in files:
            p = Path(folder) / name
            rel = p.relative_to(root).as_posix()
            if p.is_symlink() or rel not in expected or not eligible(rel):
                raise SystemExit("Arquivo fora da lista: " + rel)
            data = p.read_bytes()
            if b"\0" in data or data.startswith((b"\x7fELF", b"PK\x03\x04", b"\x1f\x8b")):
                raise SystemExit("Conteúdo não textual: " + rel)
            actual.add(rel)
            manifest.append({"path": rel, "sha256": hashlib.sha256(data).hexdigest()})
    if set(expected) != actual:
        raise SystemExit("Checkout não corresponde à lista de fontes")
    out.write_text(json.dumps({"upstream": EXPECTED, "count": len(manifest),
                               "files": sorted(manifest, key=lambda x: x["path"])}, indent=2) + "\n")
    print(f"GENERIC_SOURCE_FILTER_PASS ({len(manifest)} arquivos; filtro de conteúdo, não aprovação de licença)")

if __name__ == "__main__":
    if len(sys.argv) != 4 or sys.argv[1] not in {"plan", "verify"}:
        raise SystemExit("Uso: export_generic_source.py plan|verify REPO SAIDA")
    command, root, dest = sys.argv[1], Path(sys.argv[2]).resolve(), Path(sys.argv[3]).resolve()
    chosen = plan(root)
    if command == "plan":
        dest.write_text("".join("/" + path + "\n" for path in chosen))
    else:
        verify(root, set(chosen), dest)
