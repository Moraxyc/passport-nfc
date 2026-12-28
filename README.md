# Passport NFC

Android app for reading and verifying ICAO 9303 e-passports over NFC. Package ID: `com.moraxyc.passportreader`.

## Features

- **Overview**: Identity fields, portrait and remaining validity. Full dates entered on the scan form disambiguate two-digit MRZ years; a full date of birth in DG11 takes precedence.
- **Verification**: Validates data group hashes, EF.SOD CMS signature, and the document signer against the bundled CSCA master list, then checks revocation against a signed ICAO CRL. Fingerprints (DG3) and iris records (DG4) require terminal authorization and are skipped. Chip authentication is reported separately.
- **Chip**: MRZ, chip images, security protocols, raw chip file hex viewer and `EF_SOD.bin` export (treat exported files as sensitive).

## Intent API

External callers can launch `com.moraxyc.passportreader.REQUEST`.

- `passiveAuth`: only `Pass` indicates full passive authentication success.
- `revocation`: `NOT_REVOKED`, `REVOKED`, `UNKNOWN` or `NOT_CHECKED` (local verification failed).

See [PRIVACY.md](PRIVACY.md) for network and storage behavior.

## CSCA Master List

The bundled trust store lives at `app/src/main/assets/masterList`.

- **Automated monthly PR**: `.github/workflows/update-masterlist.yml` fetches and verifies the German BSI CSCA Master List via `scripts/update_masterlist.py --source bsi`.
- **Manual ICAO import**: Download the ICAO Master List (`.ml`) or ICAO PKD LDIF (`icaopkd-002-complete-*.ldif`) after completing ICAO's terms/CAPTCHA, then run:

```bash
python3 scripts/update_masterlist.py --input path/to/file.ml
```

## Build & Release

```bash
./gradlew testDebugUnitTest assembleDebug
# or with Nix:
nix-shell --run "./gradlew testDebugUnitTest assembleDebug"
```

Release builds sign the APK when `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD` are set. Pushing a `v*` tag triggers `.github/workflows/release.yml`, which verifies tests and APK signature using repository secrets (`RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`) and publishes the APK to GitHub Releases.

## Dependencies

- JMRTD (LGPL 3.0)
- SCUBA (LGPL 3.0)
- Spongy Castle / Bouncy Castle (Bouncy Castle Licence)
- JP2 for Android (BSD 2-Clause)
- JNBIS (Apache 2.0)
- Material Components for Android (Apache 2.0)

## License

Licensed under the [Apache License 2.0](LICENSE). Forked from [tananaev/passport-reader](https://github.com/tananaev/passport-reader).
