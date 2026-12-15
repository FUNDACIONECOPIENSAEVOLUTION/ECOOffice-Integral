# V22 — Google Play distribution candidate

Two distribution channels share applicationId and document functionality. GitHub release retains explicit user-driven updater and certificate checks. The playRelease build removes REQUEST_INSTALL_PACKAGES and the update FileProvider from the merged manifest, prevents GitHub update downloads and installer launch, and directs users to Google Play. CI builds unsigned APK/AAB and fails if APK still declares REQUEST_INSTALL_PACKAGES. The candidate is not an approved Play release, nor an assurance of Play Protect acceptance.

Official guidance:
- https://support.google.com/googleplay/android-developer/answer/12085295
- https://developers.google.com/android/play-protect/warning-dev-guidance
- https://developer.android.com/developer-verification

Before submission: register organization and package, verify ownership and retain current signing certificate using supported Play App Signing key import (do not create replacement application signing key); check current target API, native library page-size compatibility, privacy/data safety, licensing, vulnerability audit and physical tests. Upload AAB signed with authorized upload key only after registration. Google approval and physical installation pending. If Play Protect blocks a GitHub APK, record exact warning, version, hash and submit official review after investigation. Never disable or evade Play Protect.
