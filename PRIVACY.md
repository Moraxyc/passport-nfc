# Privacy Policy

The app stores the passport number, date of birth and expiry date in device preferences. When you scan a passport page with the camera or choose a photo, optical recognition runs locally in memory using Google ML Kit and only the three extracted fields are saved. The `bundled` variant ships the model in the app. The `gms` variant downloads and runs the model through Google Play services, where Google Play services' own data practices apply. ML Kit's direct-upload datatransport components are removed from the app manifest. It reads the chip and verifies signatures locally.

If you export `EF_SOD.bin`, the system document picker writes a copy of the signed security object to your chosen destination.

After local signature verification, the app requests the issuer's public certificate revocation list over HTTPS from `pkddownload1.icao.int` or `pkddownload2.icao.int`. ICAO sees your IP address, request time and issuing authority. The certificate serial number is checked locally; no passport number, personal details, photo or certificate leaves the device. A verified list is cached in memory for up to one hour or until it expires.
