# Passport NFC

Android app for reading and verifying ICAO 9303 e-passports over NFC. See [PRIVACY.md](PRIVACY.md) for network and storage details.

## Features

- Scan the passport biodata page MRZ via camera or photo gallery to fill NFC access details
- Read identity fields, portrait, MRZ, security protocols, and raw chip files
- Passive authentication (data group hashes, EF.SOD, bundled CSCA master list, ICAO CRL) and chip authentication
- Export `EF_SOD.bin`

## Intent API

Action: `com.moraxyc.passportreader.REQUEST`

- `passiveAuth`: `Pass`, `Failed`, `Unknown`
- `revocation`: `NOT_REVOKED`, `REVOKED`, `UNKNOWN`, `NOT_CHECKED`

## CSCA Master List

```bash
python3 scripts/update_masterlist.py --source bsi
python3 scripts/update_masterlist.py --input <file.ml|file.ldif>
```

## Variants

- `bundled`: ships the ML Kit text recognition model in the APK and works without Google Play services.
- `gms`: uses the model from Google Play services, downloaded on first use; much smaller APK.

Release APKs are split by ABI (`arm64-v8a`, `armeabi-v7a`).

## Building

```bash
./gradlew test assembleDebug
nix-shell --run "./gradlew test assembleDebug"
```

Signed release: set `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD`, then run `./gradlew assembleRelease`.

## License

[Apache License 2.0](LICENSE). Forked from [tananaev/passport-reader](https://github.com/tananaev/passport-reader).

Third-party libraries: JMRTD (LGPL 3.0), SCUBA (LGPL 3.0), Spongy Castle / Bouncy Castle (Bouncy Castle Licence), JP2 for Android (BSD 2-Clause), JNBIS (Apache 2.0), Material Components for Android (Apache 2.0), AndroidX CameraX (Apache 2.0), Google ML Kit Text Recognition (Google APIs Terms of Service).
