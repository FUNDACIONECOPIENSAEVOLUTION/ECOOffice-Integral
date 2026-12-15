# Play Protect incident — 2026-12-15

Confirmed on Motorola: installed V14; Android returned INSTALL_FAILED_VERIFICATION_FAILURE on repeated update attempts. User saw harmful-app blocking warning. V22 GitHub APK downloaded locally, SHA-256 86df1ca2cdb68e6c1295c3b5d7c4e197b46761f88825ebd2fde538b8049e2316, APK v2/v3 signatures verified, certificate SHA-256 b1c01bebf541b2d9e4c4dc21d5e4f3bec90c53940784dd9355c29d03e2cc8e98. These establish integrity, not safety or Google approval.

## Remediation
- Preserve package and signing key; do not bypass verifier or force installation.
- Audit Rust and Android dependencies and final APK permissions; review updater network and storage behavior.
- Request official Google review after assessing findings: https://developers.google.com/android/play-protect/warning-dev-guidance
- Independent distribution developer registration: https://developer.android.com/developer-verification
- Keep GitHub as distribution channel, with explicit user consent for installation and existing signature/digest checks.
- Record exact detection category if provided. Do not claim false positive until substantiated.
- Resume physical acceptance when the security issue is resolved.

## Evidence
https://github.com/FUNDACIONECOPIENSAEVOLUTION/ECOOffice-Integral/releases/tag/android-v22
https://github.com/FUNDACIONECOPIENSAEVOLUTION/ECOOffice-Integral/actions/runs/49569454179
