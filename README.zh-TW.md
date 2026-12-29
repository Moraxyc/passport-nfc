<h1 align="center">
  <img src="icon.svg" width="80" alt=""><br>
  護照驗證
</h1>

<p align="center">在 Android 上透過 NFC 讀取電子護照，並驗證數位簽章。</p>

<p align="center">
  <a href="README.md">English</a> · <a href="README.zh-CN.md">简体中文</a> · <strong>繁體中文</strong> · <a href="README.ja.md">日本語</a> · <a href="README.ko.md">한국어</a>
</p>

<p align="center">
  <img src="docs/screenshots/scan.zh-TW.png" width="31%" alt="掃描機讀區">
  <img src="docs/screenshots/nfc.zh-TW.png" width="31%" alt="讀取晶片">
  <img src="docs/screenshots/result.zh-TW.png" width="31%" alt="驗證結果">
</p>

## 使用方式

1. 掃描護照個人資料頁下方的兩行機讀碼，或從相簿選擇個人資料頁的照片。
2. 將手機背面貼近護照，讀取晶片中的個人資料與護照照片。
3. 查看被動驗證、憑證廢止狀態與晶片驗證結果。應用程式透過 HTTPS 從 ICAO PKD 取得簽發國的憑證廢止清單（CRL）。

## 下載

前往 [GitHub Releases](https://github.com/Moraxyc/passport-nfc/releases/latest) 取得 APK。多數裝置使用 **bundled（`arm64-v8a`）**；32 位元 ARM 裝置使用 `armeabi-v7a`。

| 版本 | Android | OCR 模型 |
| --- | --- | --- |
| `bundled` | 6.0+ | 內建於 APK |
| `gms` | 7.0+ | 首次使用時透過 Google Play 服務下載 |

---

[開發說明](docs/DEVELOPMENT.md) · [隱私權政策](PRIVACY.md) · [授權條款](LICENSE) · [第三方聲明](NOTICE.md) · 衍生自 [tananaev/passport-reader](https://github.com/tananaev/passport-reader)
