# ECOAI Android / EcoMobile-OS integration

Status: proposed architecture, not implemented. EcoMobile repository not yet located.

Start with an ordinary Android application using Kotlin and a Rust JNI library compiled for arm64-v8a with Android NDK. Use a bound service with explicit caller authorization; avoid exporting the service by default. Run inference off the UI thread with cancellation, bounded context and one active model. Use a pinned llama.cpp native library rather than launching desktop executables. Store models in app-private storage, verify hashes and licenses, and require explicit user import. No network permission for offline mode.

Phase 2: expose a versioned Binder/AIDL interface for authorized ECOOffice, ECOFiles and ECOAgent clients. Use signature permissions and caller checks. No privileged system actions from model output. Only integrate as an AOSP system service after app-level validation, SELinux policy review and device-specific testing. Keep telephony, boot, drivers and core Android services unchanged.

Target investigation: Motorola bogota / MediaTek MT6855 / ARM64. Confirm device tree and actual hardware before building or flashing. Do not flash an unverified image. Rattle remains an isolated research experiment until compiler, license, ARM64 support and benchmarks are verified.

Benchmarks: peak RSS, cold start, tokens/sec, battery drain, thermal throttling, cancellation latency, low-memory behavior, offline operation. PDF JavaScript compatibility is independent of native inference; never grant PDF scripts access to privileged APIs.

Acceptance: reproducible Android build, emulator tests, real device tests, permission isolation, no regression to existing ECOOffice functionality. No performance claims until measured.
