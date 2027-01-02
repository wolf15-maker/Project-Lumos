#!/usr/bin/env bash
# Reproducible source inputs; debug-signed, not a production signing key.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
if [ "$#" -ne 4 ]; then echo "usage: build.sh <patched-upstream> <host-build> <ndk> <output-dir>" >&2; exit 2; fi
src="$(realpath "$1")"; core="$(realpath "$2")"; ndk="$(realpath "$3")"; out="$(realpath -m "$4")"
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
: "${sdk:?Set ANDROID_HOME or ANDROID_SDK_ROOT}"
bt="$sdk/build-tools/35.0.0"; jar="$sdk/platforms/android-35/android.jar"
[ ! -e "$out" ] || { echo "Refusing existing output: $out" >&2; exit 2; }
for tool in "$bt/aapt2" "$bt/d8" "$bt/zipalign" "$bt/apksigner"; do test -x "$tool"; done
for tool in javac jar keytool python3 git; do command -v "$tool" >/dev/null; done
test -f "$jar";test -f "$core/libnxhost.so"
python3 "$here/../public-core/prepare.py" verify --source "$src"
mkdir -p "$out/classes" "$out/dex" "$out/payload/lib/arm64-v8a" "$out/test"
javac -d "$out/test" "$here/java/org/projectlumos/publicedition/BundleImport.java" "$here/tests/ImportTest.java"
java -cp "$out/test" org.projectlumos.publicedition.ImportTest
toolchain="$ndk/toolchains/llvm/prebuilt/linux-x86_64"
clang="$toolchain/bin/aarch64-linux-android33-clang"
test -x "$clang"
"$clang" -shared -O2 -g -fPIC -std=gnu11 -Wall -Wextra -Werror \
  -I"$src/dm/host/android" -I"$src/dm/gfx/vk_android" \
  "$here/native/bridge.c" -L"$core" -lnxhost -landroid -llog \
  -Wl,--no-undefined,-soname,liblumosbridge.so,-z,max-page-size=16384,-z,common-page-size=16384 \
  -o "$out/payload/lib/arm64-v8a/liblumosbridge.so"
cp "$core/libnxhost.so" "$out/payload/lib/arm64-v8a/"
cp "$toolchain/sysroot/usr/lib/aarch64-linux-android/libc++_shared.so" "$out/payload/lib/arm64-v8a/"
# Native dependencies must be Android platform libraries or the packaged runtime.
python3 - "$toolchain/bin/llvm-readelf" "$out/payload/lib/arm64-v8a" <<'PY'
import subprocess, re, sys, pathlib
binpath, root=sys.argv[1],pathlib.Path(sys.argv[2])
allowed={p.name for p in root.glob("*.so")}|{"libc.so","libm.so","libdl.so","liblog.so","libandroid.so","libaaudio.so","libmediandk.so","libz.so","libvulkan.so","libatomic.so","libstdc++.so"}
for p in root.glob("*.so"):
 h=subprocess.check_output([binpath,"-h",str(p)],text=True)
 assert "AArch64" in h and "DYN" in h,p
 d=subprocess.check_output([binpath,"-d",str(p)],text=True)
 need=set(re.findall(r"Shared library: \[(.*?)\]",d))
 assert need<=allowed,(p,need-allowed)
 assert "RUNPATH" not in d and "RPATH" not in d, p
print("NATIVE_ABI_AND_DEPS_PASS")
PY
find "$here/java" -type f -name '*.java' -print0 | xargs -0 javac -source 8 -target 8 -encoding UTF-8 -bootclasspath "$jar" -d "$out/classes"
jar cf "$out/classes.jar" -C "$out/classes" .
"$bt/d8" --lib "$jar" --min-api 33 --output "$out/dex" "$out/classes.jar"
cp "$out/dex/classes.dex" "$out/payload/"
"$bt/aapt2" compile --dir "$here/res" -o "$out/res.zip"
"$bt/aapt2" link -I "$jar" --manifest "$here/AndroidManifest.xml" \
  --min-sdk-version 33 --target-sdk-version 35 --version-code 1 --version-name 1.1.1-public.1 \
  -o "$out/unsigned.apk" "$out/res.zip"
# Keep the corresponding source location and the original license notices with the APK.
python3 - "$src" "$ndk" "$here" "$out" <<'PY'
from pathlib import Path
import sys,subprocess,shutil,zipfile
src,ndk,here,out=map(Path,sys.argv[1:])
payload=out/"payload"; license_dir=payload/"assets"/"licenses"; license_dir.mkdir(parents=True)
for rel in ("LICENSE","android/NOTICE.md"):
    p=src/rel
    dest=license_dir/"upstream"/rel
    dest.parent.mkdir(parents=True,exist_ok=True);shutil.copyfile(p,dest)
for area in ("dm/third_party","dm/peanuts","dm/gfx","android/host"):
    for p in (src/area).rglob("*"):
        if not p.is_file() or p.is_symlink():continue
        if not p.name.upper().startswith(("LICENSE","COPYING","NOTICE")):continue
        if p.stat().st_size>1024*1024:continue
        try:p.read_text(encoding="utf-8")
        except UnicodeError:continue
        dest=license_dir/"upstream"/p.relative_to(src)
        dest.parent.mkdir(parents=True,exist_ok=True);shutil.copyfile(p,dest)
for name in ("NOTICE","NOTICE.toolchain","source.properties"):
    p=ndk/name
    if p.is_file():
        dest=license_dir/"ndk"/name;dest.parent.mkdir(parents=True,exist_ok=True);shutil.copyfile(p,dest)
shutil.copyfile(here/"LICENSE",license_dir/"Lumos-MIT.txt")
commit=subprocess.check_output(["git","-C",str(here),"rev-parse","HEAD"],text=True).strip()
(license_dir/"SOURCE.txt").write_text(
    "Project Lumos Public experimental 1.1.1-public.1\n"
    "Corresponding application source, build scripts and native patches: https://github.com/wolf15-maker/Project-Lumos/tree/"+commit+"\n"
    "Underlying host source: https://github.com/igawa6/peanuts-native/tree/6eb10e52955e8094d7b47a8dd2baba91b656f46d\n"
    "Android NDK r28c (28.2.13676358), NX_GENERIC_HOST=ON, NX_LSFG=OFF, external coop disabled.\n"
    "No game data, profiles, saves, third-party driver binaries or user signing keys included.\n")
with zipfile.ZipFile(out/"unsigned.apk","a",compression=zipfile.ZIP_STORED) as z:
    for p in sorted(payload.rglob("*")):
        if p.is_file():z.write(p,p.relative_to(payload).as_posix())
print("PAYLOAD_PREPARED")
PY
"$bt/zipalign" -P 16 -f 4 "$out/unsigned.apk" "$out/aligned.apk"
# Ephemeral local debug signing. Never copy a user's keystore or upload this keystore.
keytool -genkeypair -noprompt -keystore "$out/preview-signing.p12" -storetype PKCS12 \
  -storepass android -keypass android -alias lumospreview -keyalg RSA -keysize 3072 -validity 365 \
  -dname "CN=Project Lumos Public Preview"
apk="$out/Project-Lumos-Public-1.1.1.apk"
"$bt/apksigner" sign --ks "$out/preview-signing.p12" --ks-type PKCS12 --ks-pass pass:android \
   --key-pass pass:android --out "$apk" "$out/aligned.apk"
"$bt/apksigner" verify --verbose --print-certs "$apk"
"$bt/zipalign" -c -P 16 4 "$apk"
"$bt/aapt2" dump badging "$apk" > "$out/badging.txt"
sed -n '1,12p' "$out/badging.txt"
grep -F "package: name='org.projectlumos.publicedition' versionCode='1' versionName='1.1.1-public.1'" "$out/badging.txt"
python3 - "$apk" <<'PY'
import zipfile,sys,hashlib
from pathlib import Path
p=Path(sys.argv[1])
with zipfile.ZipFile(p) as z:
    assert z.testzip() is None
    names=z.namelist();assert len(names)==len(set(names))
    required={"lib/arm64-v8a/libnxhost.so","lib/arm64-v8a/liblumosbridge.so","lib/arm64-v8a/libc++_shared.so","classes.dex","AndroidManifest.xml","assets/licenses/SOURCE.txt"}
    assert required<=set(names)
    assert all(n.startswith(("assets/licenses/","META-INF/","res/")) or n in required or n=="resources.arsc" for n in names),names
    assert all(z.getinfo(n).compress_type==zipfile.ZIP_STORED for n in required if n.endswith(".so"))
h=hashlib.sha256(p.read_bytes()).hexdigest()
(p.parent/"SHA256SUMS").write_text(h+"  "+p.name+"\n")
print("PUBLIC_APK_BUILD_PASS",p.name,h,p.stat().st_size)
print("DEBUG_SIGNED_PREVIEW; DEVICE_EXECUTION_NOT_VALIDATED")
PY
rm -f "$out/preview-signing.p12"
