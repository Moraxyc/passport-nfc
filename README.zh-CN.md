<h1 align="center">
  <img src="icon.svg" width="80" alt=""><br>
  护照核验
</h1>

<p align="center">在 Android 上通过 NFC 读取电子护照并验证数字签名。</p>

<p align="center">
  <a href="README.md">English</a> · <strong>简体中文</strong> · <a href="README.zh-TW.md">繁體中文</a> · <a href="README.ja.md">日本語</a> · <a href="README.ko.md">한국어</a>
</p>

<p align="center">
  <img src="docs/screenshots/scan.zh-CN.png" width="31%" alt="扫描机读码">
  <img src="docs/screenshots/nfc.zh-CN.png" width="31%" alt="读取芯片">
  <img src="docs/screenshots/result.zh-CN.png" width="31%" alt="验证结果">
</p>

## 使用

1. 扫描护照信息页底部的两行机读码，或从相册选择信息页照片。
2. 将手机背面贴紧护照，读取芯片中的个人资料与证件照。
3. 查看被动认证、证书吊销状态和芯片认证结果。应用通过 HTTPS 从 ICAO PKD 获取签发国的证书吊销列表（CRL）。

## 下载

前往 [GitHub Releases](https://github.com/Moraxyc/passport-nfc/releases/latest) 获取安装包。多数设备选 **bundled（`arm64-v8a`）**，32 位 ARM 设备选 `armeabi-v7a`。

| 版本 | Android | 文字识别模型 |
| --- | --- | --- |
| `bundled` | 6.0+ | 内置于 APK |
| `gms` | 7.0+ | 首次使用时通过 Google Play 服务下载 |

---

[开发文档](docs/DEVELOPMENT.md) · [隐私政策](PRIVACY.md) · [许可证](LICENSE) · [第三方声明](NOTICE.md) · 派生自 [tananaev/passport-reader](https://github.com/tananaev/passport-reader)
