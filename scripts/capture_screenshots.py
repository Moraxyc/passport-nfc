#!/usr/bin/env python3
"""Capture README images from an unlocked Android device."""

import json
import subprocess
from contextlib import ExitStack
from pathlib import Path
from xml.etree import ElementTree

ROOT = Path(__file__).resolve().parents[1]
APKS = ROOT / "app/build/outputs/apk"
PACKAGE = "com.moraxyc.passportreader.screenshots"
TEST = PACKAGE + ".test"


def apk(folder, package, abi=None):
    metadata = json.loads((folder / "output-metadata.json").read_text())
    if metadata["applicationId"] != package:
        raise SystemExit(f"Expected a screenshot build for {package}")
    for item in metadata["elements"]:
        if abi is None or {"filterType": "ABI", "value": abi} in item["filters"]:
            return folder / item["outputFile"]
    raise SystemExit(f"No APK for {abi}")


def main():
    serial = subprocess.check_output(["adb", "get-serialno"], timeout=10, text=True).strip()

    def adb(*args):
        return subprocess.check_output(["adb", "-s", serial, *args], timeout=90)

    if int(adb("shell", "getprop", "ro.build.version.sdk")) < 33:
        raise SystemExit("Per-app locales require Android 13 or newer")
    abi = adb("shell", "getprop", "ro.product.cpu.abi").decode().strip()
    subprocess.run([
        "./gradlew", "-PreadmeScreenshots", ":app:assembleBundledScreenshots",
        ":app:assembleBundledScreenshotsAndroidTest",
    ], cwd=ROOT, check=True, timeout=600)
    app = apk(APKS / "bundled/screenshots", PACKAGE, abi)
    test = apk(APKS / "androidTest/bundled/screenshots", TEST)
    installed = adb("shell", "pm", "list", "packages", PACKAGE).decode().splitlines()
    if any(f"package:{name}" in installed for name in (PACKAGE, TEST)):
        raise SystemExit("Screenshot packages already installed. Remove them before running.")

    images = {}
    with ExitStack() as cleanup:
        for package, path in [(PACKAGE, app), (TEST, test)]:
            print(f"Installing {package}", flush=True)
            adb("install", "-t", "-R", path)
            cleanup.callback(adb, "uninstall", package)
        output = adb("shell", "am", "instrument", "-w", "-e", "class",
                     "com.moraxyc.passportreader.ReadmeScreenshots",
                     f"{TEST}/androidx.test.runner.AndroidJUnitRunner").decode()
        print(output)
        if "OK (1 test)" not in output:
            raise SystemExit("Screenshot test failed")
        config = ElementTree.parse(ROOT / "app/src/main/res/xml/locales_config.xml")
        for locale in config.findall("locale"):
            tag = locale.attrib["{http://schemas.android.com/apk/res/android}name"]
            suffix = "" if tag == "en" else f".{tag}"
            for screen in ("scan", "nfc", "result"):
                name = f"{screen}{suffix}.png"
                data = adb("exec-out", "run-as", PACKAGE, "cat", f"files/{screen}.{tag}.png")
                if not data.startswith(b"\x89PNG\r\n\x1a\n") or not data.endswith(b"IEND\xaeB`\x82"):
                    raise SystemExit(f"Incomplete PNG: {name}")
                images[name] = data

    for name, data in images.items():
        (ROOT / "docs/screenshots" / name).write_bytes(data)
        print(f"Saved {name}")


if __name__ == "__main__":
    main()
