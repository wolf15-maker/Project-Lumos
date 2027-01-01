#!/usr/bin/env bash
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
SDK="${ANDROID_HOME:?}"
BT="$SDK/build-tools/35.0.0"
JAR="$SDK/platforms/android-35/android.jar"
SRC="${RUNNER_TEMP:?}/lumos-upstream"
B="$RUNNER_TEMP/lumos-host-build"
R="$RUNNER_TEMP/lumos-host-report"
W="$RUNNER_TEMP/lumos-community-build"
OUT="$RUNNER_TEMP/lumos-community-output"
POLICY="${LUMOS013_POLICY_LIB:?}"
PKG=org.projectlumos.community.rust013.r2
mkdir -p "$W/classes" "$W/dex" "$W/stage/lib/arm64-v8a" "$W/stage/assets/legal" "$OUT"
N="$W/stage/lib/arm64-v8a"
install -m 0644 "$B/libnxhost.so" "$B/libnxlaunch.so" "$B/libnxadreno.so" "$B/libhook_impl.so" "$B/libmain_hook.so" "$POLICY" "$N/"
# Verify actual linked host and launcher, architecture, 16 KiB ELF segments,
# and closure of native dependencies. No opaque or externally supplied binaries.
python3 - "$N" <<'PY'
import pathlib,re,subprocess,sys
n=pathlib.Path(sys.argv[1])
libs={p.name for p in n.glob("*.so")}
assert libs == {"libnxhost.so","libnxlaunch.so","liblumos007_policy.so","libnxadreno.so","libhook_impl.so","libmain_hook.so"}, libs
systems={"libc.so","libdl.so","libm.so","liblog.so","libandroid.so","libz.so","libaaudio.so","libmediandk.so","libvulkan.so"}
for p in n.glob("*.so"):
    h=subprocess.check_output(["readelf","-h",p],text=True)
    assert re.search(r"Machine:\s*AArch64",h),p
    a=[int(x.split()[-1],16) for x in subprocess.check_output(["readelf","-lW",p],text=True).splitlines() if x.strip().startswith("LOAD ")]
    assert a and min(a)>=16384,(p,a)
    d=subprocess.check_output(["readelf","-dW",p],text=True)
    needs=set(re.findall(r"Shared library: \[([^\]]+)\]",d))
    assert needs <= libs|systems,(p,needs)
    if p.name=="libnxhost.so": assert "liblumos007_policy.so" in needs
    if p.name=="libnxlaunch.so": assert "libnxhost.so" in needs
print("LUMOS_COMMUNITY_ELF_CLOSURE_PASS")
PY

# Preserve source and dependency notices. The selected source manifest is only
# the previously verified source-only checkout; game profiles are not copied.
ONLINE="$(python3 "$SRC/scripts/fetch_online_deps.py" --path)"
SYSROOT="$(rustc +1.101.0 --print sysroot)"
python3 - "$SRC" "$ONLINE" "$R/source-manifest.json" "$W/stage/assets/legal" "$SYSROOT" <<'PY'
import json, pathlib, re, shutil, sys
src,online,manifest,out,sysroot=map(pathlib.Path,sys.argv[1:])
meta=json.loads(manifest.read_text())
rx=re.compile(r"^(LICENSE|LICENCE|COPYING|NOTICE|COPYRIGHT|AUTHORS|PATENTS)([._-].*)?$",re.I)
for row in meta["files"]:
    p=pathlib.PurePosixPath(row["path"])
    if rx.match(p.name) and (p.name=="LICENSE" or p.parts[0] in ("dm","android")):
        dest=out/"upstream"/p
        dest.parent.mkdir(parents=True,exist_ok=True)
        shutil.copyfile(src/p,dest)
for rel in ("mbedtls/LICENSE","mbedtls/tf-psa-crypto/LICENSE","nghttp2/COPYING"):
    p=online/rel
    assert p.is_file(),p
    dest=out/"online-dependencies"/rel
    dest.parent.mkdir(parents=True,exist_ok=True)
    shutil.copyfile(p,dest)
assert (out/"upstream/LICENSE").is_file()
assert (out/"upstream/android/NOTICE.md").is_file()
# Minimal Rust toolchain layouts may or may not carry the standard library texts.
# Copy authoritative installed license files if available; caller fills missing
# standard-license texts from pinned official source.
rustout=out/"rust-std"
rustout.mkdir(exist_ok=True)
for name in ("LICENSE-APACHE","LICENSE-MIT","COPYRIGHT"):
    candidates=[p for p in (sysroot/name, sysroot/"share/doc/rust"/name, sysroot/"share/doc/rust/html"/name) if p.is_file()]
    if candidates:
        shutil.copyfile(candidates[0],rustout/name)
(out/"BUILD-SOURCE.txt").write_text(
    "Project Lumos Rust013 Community\n"
    "Upstream: https://git.eden-emu.dev/Wick3dPhant0m/BananaNative.git\n"
    "Revision: 3b3805f29b14a73b9a6439ebe146bc70f9886d0b\n"
    "Project source: https://github.com/wolf15-maker/Project-Lumos\n"
    "Rust: 1.101.0; NDK: 30.0.16248370; NX_LSFG=OFF\n"
    "Catalog: original zero-ID compile-only fixture; no game programs.\n"
    "Some preserved source notices refer to excluded features.\n")
PY
for f in LICENSE-APACHE LICENSE-MIT COPYRIGHT; do
  if [ ! -s "$W/stage/assets/legal/rust-std/$f" ]; then
    curl --fail --location --proto '=https' --retry 2 --max-time 60 \
      "https://raw.githubusercontent.com/rust-lang/rust/1.101.0/$f" -o "$W/stage/assets/legal/rust-std/$f"
  fi
  test -s "$W/stage/assets/legal/rust-std/$f"
done
printf 'Project Lumos build revision: %s\n' "${GITHUB_SHA:?}" >> "$W/stage/assets/legal/BUILD-SOURCE.txt"

mkdir -p "$W/import-tests" "$W/stage/assets/legal/lumos"
javac -encoding UTF-8 -d "$W/import-tests" "$HERE/PackArchive.java" "$HERE/PackArchiveTest.java"
java -cp "$W/import-tests" org.projectlumos.community.rust013.PackArchiveTest | tee "$OUT/import-tests.txt"
javac -encoding UTF-8 -d "$W/import-tests" "$HERE/DriverR2.java" "$HERE/DriverR2Test.java"
java -cp "$W/import-tests" org.projectlumos.community.rust013.DriverR2Test | tee "$OUT/driver-tests.txt"
cp "$HERE/LICENSE.md" "$W/stage/assets/legal/lumos/LICENSE.md"
cp "$SRC/dm/gfx/vk_android/lsfg/COPYING" "$W/stage/assets/legal/lumos/COPYING"
javac -encoding UTF-8 --release 8 -classpath "$JAR" -d "$W/classes" "$HERE/Native.java" "$HERE/MainActivity.java" "$HERE/RuntimeActivity.java" "$HERE/PackArchive.java" "$HERE/DriverR2.java" "$HERE/TouchPad.java"
mapfile -d '' classes < <(find "$W/classes" -type f -name '*.class' -print0)
"$BT/d8" --lib "$JAR" --min-api 33 --output "$W/dex" "${classes[@]}"
cp "$W/dex/classes.dex" "$W/stage/classes.dex"
"$BT/aapt2" link -I "$JAR" --manifest "$HERE/AndroidManifest.xml" -o "$W/unsigned-unaligned.apk"
(
  cd "$W/stage"
  zip -q -0 "$W/unsigned-unaligned.apk" classes.dex lib/arm64-v8a/*.so
  zip -q -r "$W/unsigned-unaligned.apk" assets/legal
)
"$BT/zipalign" -P 16 -f 4 "$W/unsigned-unaligned.apk" "$W/aligned.apk"
# A local ephemeral CI test key; never exported or used for the existing app.
keytool -genkeypair -noprompt -storetype PKCS12 -keystore "$W/community-test.p12" \
  -storepass lumoscommunitytest -keypass lumoscommunitytest -alias preview -keyalg RSA -keysize 2048 -validity 3650 \
  -dname "CN=Project Lumos Community Test"
APK="$OUT/Project-Lumos-Rust013-Community-ARM64.apk"
"$BT/apksigner" sign --ks "$W/community-test.p12" --ks-key-alias preview \
  --ks-pass pass:lumoscommunitytest --key-pass pass:lumoscommunitytest --v1-signing-enabled false \
  --v2-signing-enabled true --v3-signing-enabled true --v4-signing-enabled false --out "$APK" "$W/aligned.apk"
"$BT/apksigner" verify --verbose --print-certs "$APK" | tee "$OUT/signature.txt"
"$BT/zipalign" -c -P 16 -v 4 "$APK" | tee "$OUT/alignment.txt"
"$BT/aapt2" dump badging "$APK" | tee "$OUT/package.txt"
grep -Fq "package: name='$PKG'" "$OUT/package.txt"
if grep -E 'uses-permission|application-debuggable' "$OUT/package.txt" | grep -vFx "uses-permission: name='android.permission.INTERNET'"; then
    echo "Unexpected permission or debuggability" >&2; exit 1
fi
python3 - "$APK" "$W/stage/assets/legal" <<'PY'
import pathlib,sys,zipfile
apk,legal=map(pathlib.Path,sys.argv[1:])
with zipfile.ZipFile(apk) as z:
    names=set(z.namelist())
    required={"AndroidManifest.xml","classes.dex","lib/arm64-v8a/liblumos007_policy.so",
        "lib/arm64-v8a/libnxhost.so","lib/arm64-v8a/libnxlaunch.so",
        "lib/arm64-v8a/libnxadreno.so","lib/arm64-v8a/libhook_impl.so","lib/arm64-v8a/libmain_hook.so"}
    notices={"assets/legal/"+p.relative_to(legal).as_posix() for p in legal.rglob("*") if p.is_file()}
    files={i.filename for i in z.infolist() if not i.is_dir()}
    assert len(z.namelist())==len(names)
    assert required|notices <= files <= required|notices|{"resources.arsc"}, files-(required|notices)
    assert all(z.getinfo(p).compress_type==zipfile.ZIP_STORED for p in required if p.endswith(".so"))
    assert z.testzip() is None
    print("LUMOS_COMMUNITY_APK_PAYLOAD_PASS",len(files),"files; zero game payloads")
PY
(
  cd "$OUT"
  sha256sum "$(basename "$APK")" > SHA256SUMS
)
cp "$HERE/README.md" "$OUT/LEIA-ME.txt"
echo "LUMOS013_COMMUNITY_APK_BUILD_PASS"
