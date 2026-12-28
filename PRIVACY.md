# Privacy Policy

The app stores the passport number, date of birth and expiry date in device preferences. It reads the chip and verifies signatures locally.

If you export `EF_SOD.bin`, the system document picker writes a copy of the signed security object to your chosen destination.

After local signature verification, the app requests the issuer's public certificate revocation list over HTTPS from `pkddownload1.icao.int` or `pkddownload2.icao.int`. ICAO sees your IP address, request time and issuing authority. The certificate serial number is checked locally; no passport number, personal details, photo or certificate leaves the device. A verified list is cached in memory for up to one hour or until it expires.
