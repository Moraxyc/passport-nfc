# Privacy Policy

The app remembers the passport number, date of birth and expiry date in device preferences. It reads the chip and verifies the signature locally.

If you export EF_SOD.bin, the system file picker saves a copy of the signed security object at your chosen destination. A cloud storage provider may sync that file.

After signature verification the app requests a public certificate revocation list over HTTPS from pkddownload1.icao.int or pkddownload2.icao.int. ICAO can see your IP address, the time and the issuing authority requested. The app checks the certificate serial number locally. It sends no passport number, personal details, photo or certificate to ICAO. A verified list may be reused in memory for up to an hour or until it expires, whichever comes first.

The Google Play build also includes Google ads, Firebase Analytics and Crashlytics. The regular build omits these services.

# Contact

If you have any questions or concerns, please feel free to contact us via GitHub issues.
