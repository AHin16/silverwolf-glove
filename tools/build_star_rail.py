"""Build Silver Wolf's Glove with an installed Android SDK."""

import argparse
import hashlib
import subprocess
import zipfile
from pathlib import Path
from tempfile import TemporaryDirectory
from xml.etree import ElementTree

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "app/src/starRail"
NATIVE = SOURCE / "cpp"
BUILD = ROOT / "build/star-rail"
ANDROID = "{http://schemas.android.com/apk/res/android}"
XPOSED_HASH = "f48c635f1c7469fdec0e00ad2ea0b7a6b2f5b55065784a35b7ca3a84615e8e25"


def run(*command):
    subprocess.run([str(arg) for arg in command], check=True, cwd=ROOT)


def find_ndk(sdk):
    candidates = sorted((sdk / "ndk").glob("*/toolchains/llvm/prebuilt/windows-x86_64/bin"))
    if not candidates:
        raise SystemExit("No Android NDK found under " + str(sdk / "ndk"))
    return candidates[-1]


def build_native(sdk):
    llvm = find_ndk(sdk)
    library = BUILD / "lib/arm64-v8a/libsilverwolf_glove.so"
    library.parent.mkdir(parents=True, exist_ok=True)
    run(llvm / "clang++.exe", "--target=aarch64-linux-android26", "-std=c++17", "-O2",
        "-Wall", "-Wextra", "-fvisibility=hidden", "-static-libstdc++",
        "-Wl,-z,max-page-size=16384", "-fPIC", "-shared",
        NATIVE / "mode_force.cpp", "-llog", "-ldl", "-o", library)
    run(llvm / "llvm-strip.exe", "--strip-unneeded", library)
    return [library]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--sdk", type=Path, required=True)
    parser.add_argument("--jdk", type=Path, required=True)
    parser.add_argument("--platform", default="android-36")
    parser.add_argument("--build-tools", default="35.0.0")
    args = parser.parse_args()

    jdk = args.jdk.resolve() / "bin"
    tools = args.sdk.resolve() / "build-tools" / args.build_tools
    android_jar = args.sdk.resolve() / "platforms" / args.platform / "android.jar"
    xposed_jar = ROOT / "app/libs/api-82.jar"
    if not xposed_jar.is_file() or hashlib.sha256(xposed_jar.read_bytes()).hexdigest() != XPOSED_HASH:
        parser.error("Provide the verified Xposed API 82 compile-only JAR at app/libs/api-82.jar")

    BUILD.mkdir(parents=True, exist_ok=True)
    manifest = SOURCE / "AndroidManifest.xml"
    version = ElementTree.parse(manifest).getroot().attrib[ANDROID + "versionName"]
    resources = BUILD / "resources.zip"
    unsigned = BUILD / "unsigned.apk"
    classes_jar = BUILD / "classes.jar"
    dex = BUILD / "dex.zip"
    native = build_native(args.sdk.resolve())
    run(tools / "aapt2.exe", "compile", "--dir", SOURCE / "res", "-o", resources)
    with TemporaryDirectory(dir=BUILD) as temporary:
        classes = Path(temporary) / "classes"
        generated = Path(temporary) / "generated"
        classes.mkdir()
        generated.mkdir()
        run(tools / "aapt2.exe", "link", "-I", android_jar, "--manifest", manifest,
            "--java", generated, "-o", unsigned, resources)
        sources = sorted((SOURCE / "java").rglob("*.java")) + sorted(generated.rglob("*.java"))
        run(jdk / "javac.exe", "-encoding", "UTF-8", "--release", "8", "-classpath",
            f"{android_jar};{xposed_jar}", "-d", classes, *sources)
        run(jdk / "jar.exe", "cf", classes_jar, "-C", classes, ".")
    run(jdk / "java.exe", "-cp", tools / "lib/d8.jar", "com.android.tools.r8.D8", "--min-api", "26",
        "--lib", android_jar, "--classpath", xposed_jar, "--output", dex, classes_jar)
    with zipfile.ZipFile(unsigned, "a", zipfile.ZIP_DEFLATED) as apk, zipfile.ZipFile(dex) as compiled:
        apk.writestr("classes.dex", compiled.read("classes.dex"))
        assets = SOURCE / "assets"
        for asset in sorted(assets.rglob("*")):
            if asset.is_file():
                apk.write(asset, "assets/" + asset.relative_to(assets).as_posix())
    # The native library is mapped straight from the APK, so it must stay uncompressed.
    with zipfile.ZipFile(unsigned, "a", zipfile.ZIP_STORED) as apk:
        for library in native:
            apk.write(library, "lib/arm64-v8a/" + library.name)

    aligned = BUILD / "aligned.apk"
    run(tools / "zipalign.exe", "-f", "-P", "16", "4", unsigned, aligned)
    key = ROOT / "signing/silverwolf-glove.keystore"
    key.parent.mkdir(exist_ok=True)
    if not key.exists():
        run(jdk / "keytool.exe", "-genkeypair", "-keystore", key, "-storepass", "android",
            "-keypass", "android", "-alias", "androiddebugkey", "-keyalg", "RSA", "-keysize", "2048",
            "-validity", "3650", "-dname", "CN=Silver Wolf's Glove")
    apk = ROOT / "dist" / f"silverwolf-glove-{version}.apk"
    apk.parent.mkdir(exist_ok=True)
    signer = tools / "lib/apksigner.jar"
    run(jdk / "java.exe", "-jar", signer, "sign", "--ks", key, "--ks-pass", "pass:android",
        "--key-pass", "pass:android", "--out", apk, aligned)
    run(jdk / "java.exe", "-jar", signer, "verify", "--verbose", apk)
    print(apk)


if __name__ == "__main__":
    main()


