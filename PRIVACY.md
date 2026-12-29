# Privacy Policy

## On-device processing

- Passport number, date of birth, and expiry date are saved in local app preferences.
- Camera frames and selected photos are processed in memory by Google ML Kit to extract those three fields.
- NFC chip reading and signature verification run locally on the device.

## Network requests

- **Certificate revocation**: After local signature verification succeeds, the app fetches the issuer's public CRL over HTTPS from `pkddownload1.icao.int` or `pkddownload2.icao.int`. ICAO receives your IP address, request time, and the requested CRL path (issuing authority). Serial number matching runs locally, and a verified CRL is cached in memory for up to one hour or until its `nextUpdate` time.
- **OCR model**: The `bundled` variant ships the model inside the APK. The `gms` variant downloads and runs the model through Google Play services, subject to Google Play services' data practices.
- **Telemetry components**: ML Kit's `datatransport` upload components are stripped from the app manifest.

## File export

Exporting `EF_SOD.bin` writes a copy of the chip's `EF.SOD` file to the location chosen in the system document picker.
