<h1 align="center">
  <img src="icon.svg" width="80" alt=""><br>
  パスポート検証
</h1>

<p align="center">Android で NFC を使って電子パスポートを読み取り、デジタル署名を検証します。</p>

<p align="center">
  <a href="README.md">English</a> · <a href="README.zh-CN.md">简体中文</a> · <a href="README.zh-TW.md">繁體中文</a> · <strong>日本語</strong> · <a href="README.ko.md">한국어</a>
</p>

<p align="center">
  <img src="docs/screenshots/scan.ja.png" width="31%" alt="MRZ をスキャン">
  <img src="docs/screenshots/nfc.ja.png" width="31%" alt="IC チップを読み取り">
  <img src="docs/screenshots/result.ja.png" width="31%" alt="検証結果">
</p>

## 使い方

1. 顔写真ページ下部の機械読取領域（MRZ）にある 2 行をスキャンするか、撮影済みのページの画像を選びます。
2. スマートフォンの背面をパスポートに当て、IC チップから身分事項と顔写真を読み取ります。
3. パッシブ認証、証明書の失効状況、チップ認証の結果を確認します。失効確認では ICAO PKD から発行国の証明書失効リスト（CRL）を HTTPS で取得します。

## ダウンロード

[GitHub Releases](https://github.com/Moraxyc/passport-nfc/releases/latest) から APK を取得します。通常は **bundled（`arm64-v8a`）**、32 ビット ARM 端末では `armeabi-v7a` を選びます。

| バリアント | Android | 文字認識モデル |
| --- | --- | --- |
| `bundled` | 6.0+ | APK に同梱 |
| `gms` | 7.0+ | 初回利用時に Google Play 開発者サービス経由でダウンロード |

---

[開発ドキュメント](docs/DEVELOPMENT.md) · [プライバシーポリシー](PRIVACY.md) · [ライセンス](LICENSE) · [サードパーティのライセンス](NOTICE.md) · フォーク元: [tananaev/passport-reader](https://github.com/tananaev/passport-reader)
