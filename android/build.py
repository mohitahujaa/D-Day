"""Build the D-Day Android app (no Gradle): aapt2 -> javac -> d8 -> zipalign -> apksigner.

    python android/build.py

Needs JDK 17+ and the Android SDK (platforms;android-35, build-tools;35.0.0).
Looks in ANDROID_HOME / %LOCALAPPDATA%\\Android\\Sdk and JAVA_HOME / %LOCALAPPDATA%\\Android\\jdk-*.

The Google OAuth client (the same Desktop client the PC uses) is copied from
credentials/client_secret.json into the APK at build time; it is never committed.
The signing key is kept in %LOCALAPPDATA%\\D-Day\\android-signing.keystore so
updates install over the previous version. Output: android/build/dday.apk
"""

import glob
import json
import os
import shutil
import subprocess
import sys
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.dirname(HERE))
from config import Config  # noqa: E402

BUILD = os.path.join(HERE, "build")
LOCAL = os.environ.get("LOCALAPPDATA", os.path.expanduser("~"))
SDK = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT") or os.path.join(LOCAL, "Android", "Sdk")
PLATFORM = os.path.join(SDK, "platforms", "android-35", "android.jar")
TOOLS = os.path.join(SDK, "build-tools", "35.0.0")
EXE = ".exe" if os.name == "nt" else ""
BAT = ".bat" if os.name == "nt" else ""
VERSION_CODE = 2
VERSION_NAME = "0.1.1"


def java_home() -> str:
    jdks = sorted(glob.glob(os.path.join(LOCAL, "Android", "jdk-*")))
    if jdks:
        return jdks[-1]
    if os.environ.get("JAVA_HOME"):
        return os.environ["JAVA_HOME"]
    sys.exit("JDK 17+ not found (set JAVA_HOME).")


def run(*cmd, env=None):
    print("$", " ".join(os.path.basename(c) if i == 0 else c for i, c in enumerate(cmd))[:200])
    subprocess.run(list(cmd), check=True, env=env)


def main():
    if not os.path.isfile(PLATFORM) or not os.path.isdir(TOOLS):
        sys.exit(f"Android SDK pieces missing under {SDK} (need platforms;android-35 and build-tools;35.0.0).")
    secrets = Config().resolve_client_secrets()
    if not secrets:
        sys.exit("credentials/client_secret.json not found (the Desktop OAuth client the PC uses).")
    installed = json.load(open(secrets, encoding="utf-8")).get("installed")
    if not installed:
        sys.exit("client_secret.json must be a Desktop (installed) OAuth client.")

    jdk = java_home()
    env = dict(os.environ, JAVA_HOME=jdk, PATH=os.path.join(jdk, "bin") + os.pathsep + os.environ.get("PATH", ""))
    shutil.rmtree(BUILD, ignore_errors=True)
    for d in ("res", "gen", "classes", "dex", "assets"):
        os.makedirs(os.path.join(BUILD, d))

    # Resources: the repo's res/ plus the launcher icon from the share app.
    res = os.path.join(BUILD, "res-src")
    shutil.copytree(os.path.join(HERE, "res"), res)
    os.makedirs(os.path.join(res, "mipmap-xxxhdpi"))
    shutil.copy(os.path.join(os.path.dirname(HERE), "share_app", "icon192.png"),
                os.path.join(res, "mipmap-xxxhdpi", "ic_launcher.png"))
    with open(os.path.join(BUILD, "assets", "oauth.json"), "w", encoding="utf-8") as fh:
        json.dump({"client_id": installed["client_id"], "client_secret": installed["client_secret"]}, fh)

    aapt2 = os.path.join(TOOLS, "aapt2" + EXE)
    compiled = os.path.join(BUILD, "res.zip")
    run(aapt2, "compile", "--dir", res, "-o", compiled)
    unsigned = os.path.join(BUILD, "unsigned.apk")
    run(aapt2, "link", "-I", PLATFORM, "--manifest", os.path.join(HERE, "AndroidManifest.xml"),
        "--min-sdk-version", "26", "--target-sdk-version", "35",
        "--version-code", str(VERSION_CODE), "--version-name", VERSION_NAME,
        "-A", os.path.join(BUILD, "assets"), "--java", os.path.join(BUILD, "gen"), "-o", unsigned, compiled)

    sources = glob.glob(os.path.join(HERE, "src", "**", "*.java"), recursive=True) \
        + glob.glob(os.path.join(BUILD, "gen", "**", "*.java"), recursive=True)
    run(os.path.join(jdk, "bin", "javac" + EXE), "--release", "11", "-encoding", "UTF-8", "-Xlint:-options",
        "-classpath", PLATFORM, "-d", os.path.join(BUILD, "classes"), *sources, env=env)

    classes = glob.glob(os.path.join(BUILD, "classes", "**", "*.class"), recursive=True)
    run(os.path.join(TOOLS, "d8" + BAT), "--release", "--min-api", "26", "--lib", PLATFORM,
        "--output", os.path.join(BUILD, "dex"), *classes, env=env)
    with zipfile.ZipFile(unsigned, "a") as z:
        z.write(os.path.join(BUILD, "dex", "classes.dex"), "classes.dex")

    aligned = os.path.join(BUILD, "aligned.apk")
    run(os.path.join(TOOLS, "zipalign" + EXE), "-f", "-p", "4", unsigned, aligned)

    keystore = os.path.join(LOCAL, "D-Day", "android-signing.keystore")
    if not os.path.isfile(keystore):
        os.makedirs(os.path.dirname(keystore), exist_ok=True)
        run(os.path.join(jdk, "bin", "keytool" + EXE), "-genkeypair", "-keystore", keystore, "-alias", "dday",
            "-keyalg", "RSA", "-keysize", "2048", "-validity", "10000", "-storepass", "dday-local",
            "-keypass", "dday-local", "-dname", "CN=D-Day personal build", env=env)
    out = os.path.join(BUILD, "dday.apk")
    run(os.path.join(TOOLS, "apksigner" + BAT), "sign", "--ks", keystore, "--ks-pass", "pass:dday-local",
        "--key-pass", "pass:dday-local", "--out", out, aligned, env=env)
    print(f"\nBuilt {out} ({os.path.getsize(out) // 1024} KB)")


if __name__ == "__main__":
    main()
