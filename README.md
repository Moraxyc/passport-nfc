# Passport NFC

Android app for reading and verifying ICAO 9303 e-passports over NFC.

## Features

- **Overview**: Identity fields, portrait and remaining validity. Full dates entered on the scan form disambiguate two-digit MRZ years; a full date of birth in DG11 takes precedence.
- **Verification**: Checks data group hashes, EF.SOD signature and the document signer against the bundled CSCA master list, then checks revocation against a signed ICAO CRL. Fingerprints (DG3) and iris records (DG4) require terminal authorization and are skipped. Chip authentication is reported separately.
- **Chip**: MRZ, chip images, security protocols, raw chip file viewer and `EF_SOD.bin` export.

## Intent API

Callers can start the reader with action `com.moraxyc.passportreader.REQUEST`.

- `passiveAuth`: only `Pass` indicates full passive authentication success.
- `revocation`: `NOT_REVOKED`, `REVOKED`, `UNKNOWN` or `NOT_CHECKED`.

See [PRIVACY.md](PRIVACY.md) for network and local storage details.

## Updating the CSCA Master List

```bash
# From German BSI
python3 scripts/update_masterlist.py --source bsi

# From a manually downloaded ICAO .ml or .ldif file
python3 scripts/update_masterlist.py --input path/to/file.ml
```

## Building

```bash
./gradlew testDebugUnitTest assembleDebug
# or with Nix:
nix-shell --run "./gradlew testDebugUnitTest assembleDebug"
```

For signed release builds, set `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`, then run `./gradlew assembleRelease`.

## Dependencies

- JMRTD (LGPL 3.0)
- SCUBA (LGPL 3.0)
- Spongy Castle / Bouncy Castle (Bouncy Castle Licence)
- JP2 for Android (BSD 2-Clause)
- JNBIS (Apache 2.0)
- Material Components for Android (Apache 2.0)

## License

Licensed under the [Apache License 2.0](LICENSE). Forked from [tananaev/passport-reader](https://github.com/tananaev/passport-reader).
