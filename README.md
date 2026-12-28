# e-Passport NFC Reader

[![Get it on Google Play](http://www.tananaev.com/badges/google-play.svg)](https://play.google.com/store/apps/details?id=com.tananaev.passportreader) [![Get it on F-Droid](http://www.tananaev.com/badges/f-droid.svg)](https://f-droid.org/packages/com.tananaev.passportreader)

e-Passport NFC Reader is an Android app for reading electronic passports through your device's NFC chip. It communicates with the passport's embedded chip to retrieve the data stored on it, which can be useful for identity verification and exploring the contents of biometric travel documents.

## Reading a passport

The overview shows identity details, the portrait and remaining validity. The reader uses the full dates entered on the scan form to disambiguate two-digit MRZ years. A full date of birth in DG11 takes precedence. Dates must agree with the MRZ.

Open **Verification** to inspect the CSCA trust anchor, document signer, EF.SOD signature, revocation list and data group hashes. Only groups actually read are checked. Fingerprints (DG3) and iris records (DG4) require terminal authorization and are skipped.

Open **Chip** to view the machine-readable zone, images, protocols and file inventory. **Save EF_SOD.bin** writes the original EF.SOD bytes to a location you choose. This file contains the passport’s signed data group hashes and can identify a document. Treat it as sensitive.

## Authentication results

The reader checks the data groups, the signed security object and the document signer against the bundled CSCA master list. It then checks the signer against a current, signed ICAO revocation list. A revoked certificate fails passive authentication. If the list is unavailable or cannot be verified, passive authentication is unknown. Chip authentication is optional and reported separately.

For callers using `com.tananaev.passportreader.REQUEST`, the `revocation` result is `NOT_REVOKED`, `REVOKED`, `UNKNOWN` or `NOT_CHECKED` (local verification failed). Only `Pass` in `passiveAuth` indicates success. See [Privacy](PRIVACY.md).

## Contacts

Author - Anton Tananaev ([anton.tananaev@gmail.com](mailto:anton.tananaev@gmail.com))

## Dependencies

Note that the app includes following third party dependencies:

- JMRTD - [LGPL 3.0 License](https://www.gnu.org/licenses/lgpl-3.0.en.html)
- SCUBA (Smart Card Utils) - [LGPL 3.0 License](https://www.gnu.org/licenses/lgpl-3.0.en.html)
- Spongy Castle - MIT-based [Bouncy Castle Licence](https://www.bouncycastle.org/licence.html)
- JP2 for Android - [BSD 2-Clause License](https://opensource.org/licenses/BSD-2-Clause)
- JNBIS - [Apache 2.0 License](https://www.apache.org/licenses/LICENSE-2.0)
- Material Components for Android - [Apache 2.0 License](https://www.apache.org/licenses/LICENSE-2.0)

## License

    Apache License, Version 2.0

    Licensed under the Apache License, Version 2.0 (the "License");
    you may not use this file except in compliance with the License.
    You may obtain a copy of the License at

        http://www.apache.org/licenses/LICENSE-2.0

    Unless required by applicable law or agreed to in writing, software
    distributed under the License is distributed on an "AS IS" BASIS,
    WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
    See the License for the specific language governing permissions and
    limitations under the License.
