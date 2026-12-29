<h1 align="center">
  <img src="icon.svg" width="80" alt=""><br>
  여권 검증
</h1>

<p align="center">Android에서 NFC로 전자여권을 읽고 디지털 서명을 검증합니다.</p>

<p align="center">
  <a href="README.md">English</a> · <a href="README.zh-CN.md">简体中文</a> · <a href="README.zh-TW.md">繁體中文</a> · <a href="README.ja.md">日本語</a> · <strong>한국어</strong>
</p>

<p align="center">
  <img src="docs/screenshots/scan.ko.png" width="31%" alt="MRZ 스캔">
  <img src="docs/screenshots/nfc.ko.png" width="31%" alt="칩 읽기">
  <img src="docs/screenshots/result.ko.png" width="31%" alt="검증 결과">
</p>

## 사용

1. 여권 신원정보면 하단의 기계 판독 영역(MRZ) 두 줄을 스캔하거나 갤러리에서 신원정보면을 찍은 사진을 선택합니다.
2. 휴대전화 뒷면을 여권에 가까이 대고 칩에서 신원정보와 사진을 읽습니다.
3. 수동 인증, 인증서 폐지 여부, 칩 인증 결과를 확인합니다. 앱은 HTTPS로 ICAO PKD에서 발급국의 인증서 폐지 목록(CRL)을 가져옵니다.

## 다운로드

[GitHub Releases](https://github.com/Moraxyc/passport-nfc/releases/latest)에서 APK를 받습니다. 대부분 기기는 **bundled(`arm64-v8a`)**, 32비트 ARM 기기는 `armeabi-v7a`를 사용합니다.

| 변형 | Android | 문자 인식 모델 |
| --- | --- | --- |
| `bundled` | 6.0+ | APK에 포함 |
| `gms` | 7.0+ | 최초 사용 시 Google Play 서비스로 다운로드 |

---

[개발 문서](docs/DEVELOPMENT.md) · [개인정보 처리방침](PRIVACY.md) · [라이선스](LICENSE) · [서드 파티 고지](NOTICE.md) · 원본 프로젝트: [tananaev/passport-reader](https://github.com/tananaev/passport-reader)
