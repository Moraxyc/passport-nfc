# Development

[Passport NFC](../README.md) · [Privacy](../PRIVACY.md) · [Third-party notices](../NOTICE.md)

## Build and test

Requires JDK 17+ and Android SDK Platform 37:

```bash
./gradlew test assembleDebug
```

With Nix, `shell.nix` supplies the JDK and Android SDK:

```bash
nix-shell --run "./gradlew test assembleDebug"
```

APKs are written to `app/build/outputs/apk/<flavor>/<build-type>/`, split into `arm64-v8a` and `armeabi-v7a` per flavor (`bundled` packages the ML Kit model; `gms` loads it via Google Play services).

For a signed release build, set `KEYSTORE_FILE` (absolute path), `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD`, then run `./gradlew assembleRelease`.

## README screenshots

Connect an ARM phone running Android 13 or later with NFC enabled. Keep it unlocked in portrait mode. With Python 3 and adb on PATH, run:

```bash
python3 scripts/capture_screenshots.py
```

The script installs the Bundled `screenshots` build and its test APK under separate package names, captures three screens per [app language](../app/src/main/res/xml/locales_config.xml), then uninstalls both packages. The PNGs in [docs/screenshots](screenshots/) use the phone’s theme, font scale and dynamic colors.

## Intent API

Start `com.moraxyc.passportreader.REQUEST` with `ActivityResultContracts.StartActivityForResult` to receive scan results; starting the activity directly displays results in the app.

```kotlin
val request = Intent("com.moraxyc.passportreader.REQUEST")
    .setPackage("com.moraxyc.passportreader")
    .putExtra("photoAsBase64", true)
```

### Optional input extras

| Key | Type | Meaning |
| --- | --- | --- |
| `passportNumber` | String | Document number from the MRZ |
| `dateOfBirth`, `dateOfExpiry` | String | Dates in `YYYY-MM-DD` format |
| `photoAsBase64` | Boolean | When `true`, returns raw portrait bytes as Base64 in `photoBase64`; defaults to `false` (scaled `Bitmap` in `photo`) |

The first three extras prefill the form and update saved preferences; omitted fields keep their existing values.

### Result extras

Returned with `Activity.RESULT_OK` once a scan completes. Authentication outcomes are reported in `passiveAuth`, `revocation`, and `chipAuth`.

| Key | Value |
| --- | --- |
| `firstName`, `lastName` | MRZ given names and surname with filler characters removed |
| `gender`, `state`, `nationality` | Gender, issuing state, and nationality from the MRZ |
| `passiveAuth` | `Pass`, `Failed`, or `Unknown` |
| `revocation` | `NOT_REVOKED`, `REVOKED`, `UNKNOWN`, or `NOT_CHECKED` |
| `chipAuth` | `Pass`, `Failed`, `Unknown`, or `Not supported` |
| `photo` or `photoBase64` | Optional `Bitmap` (longest side 320 px) or Base64 string, controlled by `photoAsBase64` |

Revocation lookup runs after local verification succeeds. When lookup is unavailable, `revocation` is `UNKNOWN` and `passiveAuth` is `Unknown`; when local verification fails, `revocation` stays `NOT_CHECKED`.

## CSCA master list

[scripts/update_masterlist.py](../scripts/update_masterlist.py) requires Python 3 and OpenSSL. It accepts either the German BSI download or a local ICAO `.ml` / `.ldif` file:

```bash
python3 scripts/update_masterlist.py --source bsi
python3 scripts/update_masterlist.py --input file.ml
```

The script verifies CMS integrity with `openssl cms -verify -noverify` (skipping signer trust-chain validation) and requires at least 500 unique certificates (`--min-certs`) before replacing `app/src/main/assets/masterList`. Rebuild the APK to bundle the updated list.
