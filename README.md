<h1 align="center">
  <img src="icon.svg" width="80" alt=""><br>
  Passport NFC
</h1>

<p align="center">Read e-passports over NFC on Android and verify digital signatures.</p>

<p align="center">
  <strong>English</strong> · <a href="README.zh-CN.md">简体中文</a> · <a href="README.zh-TW.md">繁體中文</a> · <a href="README.ja.md">日本語</a> · <a href="README.ko.md">한국어</a>
</p>

<p align="center">
  <img src="docs/screenshots/scan.png" width="31%" alt="Scan MRZ">
  <img src="docs/screenshots/nfc.png" width="31%" alt="Read chip">
  <img src="docs/screenshots/result.png" width="31%" alt="Verification result">
</p>

## Usage

1. Scan the two lines in the machine-readable zone (MRZ) at the bottom of the passport photo page, or choose a photo of the page from your gallery.
2. Hold the back of your phone against the passport to read personal details and the portrait from the chip.
3. Review passive authentication, certificate revocation, and chip authentication results. The app fetches the issuing country’s certificate revocation list (CRL) from ICAO PKD over HTTPS.

## Download

Get APKs from [GitHub Releases](https://github.com/Moraxyc/passport-nfc/releases/latest). Most devices use **bundled (`arm64-v8a`)**; 32-bit ARM devices use `armeabi-v7a`.

| Variant | Android | OCR model |
| --- | --- | --- |
| `bundled` | 6.0+ | Included in APK |
| `gms` | 7.0+ | Downloaded via Google Play services on first use |

---

[Development](docs/DEVELOPMENT.md) · [Privacy](PRIVACY.md) · [License](LICENSE) · [Third-party notices](NOTICE.md) · Forked from [tananaev/passport-reader](https://github.com/tananaev/passport-reader)
