"""Build with a local Android SDK, JDK 17+ and Python 3. No Gradle/downloads."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parents[1]


def run(*args):
    subprocess.run([str(arg) for arg in args], cwd=ROOT, check=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--sdk", type=Path, default=os.environ.get("ANDROID_SDK_ROOT") or os.environ.get("ANDROID_HOME"))
    parser.add_argument("--platform", default="35", help="Installed SDK platform (default: 35)")
    parser.add_argument("--build-tools", type=Path, help="Defaults to SDK build-tools/35.0.0")
    parser.add_argument("--android-jar", type=Path, help="Override compilation jar")
    parser.add_argument("--resource-apk", type=Path, help="Override resource definitions")
    parser.add_argument("--extra-api", type=Path, action="append", default=[], help="Extra compile-only jars")
    parser.add_argument("--include-tests", action="store_true", help="Build a separate APK with synthetic tests")
    args = parser.parse_args()
    if not args.sdk and (not args.android_jar or not args.build_tools):
        parser.error("Set ANDROID_SDK_ROOT or provide --sdk (or --android-jar and --build-tools)")
    sdk = args.sdk.resolve() if args.sdk else None
    api = args.android_jar or sdk / "platforms" / ("android-" + args.platform) / "android.jar"
    bt = args.build_tools or sdk / "build-tools" / "35.0.0"
    resources = args.resource_apk or api
    suffix = ".exe" if os.name == "nt" else ""
    for path in [api, resources, bt / ("aapt" + suffix), bt / ("zipalign" + suffix),
                 bt / "lib/d8.jar", bt / "lib/apksigner.jar", *args.extra_api]:
        if not path.is_file():
            parser.error("Required SDK file not found: " + str(path))
    build = ROOT / "app/build"
    output_dir = ROOT / "output/app"
    build.mkdir(parents=True, exist_ok=True)
    output_dir.mkdir(parents=True, exist_ok=True)
    key = ROOT / "app/signing/nfc-cards-dev.p12"
    key.parent.mkdir(parents=True, exist_ok=True)
    if not key.exists():
        run("keytool", "-genkeypair", "-keystore", key, "-storetype", "PKCS12",
            "-storepass", "android", "-keypass", "android", "-alias", "nfccards",
            "-keyalg", "RSA", "-keysize", "2048", "-validity", "3650",
            "-dname", "CN=NFC Cards Local Development", "-noprompt")
    # Fresh directories prevent stale classes or local fixtures entering an APK.
    with tempfile.TemporaryDirectory(prefix="public-build-", dir=build) as temp:
        work = Path(temp)
        classes, dex = work / "classes", work / "dex"
        classes.mkdir()
        dex.mkdir()
        sources = sorted((ROOT / "app/src").rglob("*.java"))
        if args.include_tests:
            sources += sorted((ROOT / "app/tests").rglob("*.java"))
        cp = os.pathsep.join(str(p) for p in [api, *args.extra_api])
        run("javac", "--release", "8", "-Xlint:-options", "-encoding", "UTF-8",
            "-d", classes, "-classpath", cp, *sources)
        run("jar", "--create", "--file", work / "classes.jar", "-C", classes, ".")
        d8_args = ["java", "-cp", bt / "lib/d8.jar", "com.android.tools.r8.D8",
                   "--min-api", "33", "--lib", api]
        for extra in args.extra_api:
            d8_args += ["--classpath", extra]
        run(*d8_args, "--output", dex, work / "classes.jar")
        run(bt / ("aapt" + suffix), "package", "-f", "-M", ROOT / "app/AndroidManifest.xml",
            "-S", ROOT / "app/res", "-I", resources, "-F", work / "unsigned.apk")
        with zipfile.ZipFile(work / "unsigned.apk", "a", compression=zipfile.ZIP_DEFLATED) as archive:
            archive.write(dex / "classes.dex", "classes.dex")
        run(bt / ("zipalign" + suffix), "-f", "-p", "4", work / "unsigned.apk", work / "aligned.apk")
        output = output_dir / ("nfc-cards-tests.apk" if args.include_tests else "nfc-cards.apk")
        signer = ["java", "-jar", bt / "lib/apksigner.jar"]
        run(*signer, "sign", "--ks", key, "--ks-pass", "pass:android",
            "--key-pass", "pass:android", "--ks-key-alias", "nfccards",
            "--out", output, work / "aligned.apk")
        run(*signer, "verify", "--verbose", output)
        print(output)


if __name__ == "__main__":
    main()
