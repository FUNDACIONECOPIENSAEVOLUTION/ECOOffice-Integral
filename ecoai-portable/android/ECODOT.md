# ECOdot companion integration

Proposed shared identity across Windows, Linux and Android. Existing Windows ECOdot/ECOIA Companion history includes Ollama at localhost:11434 and model identifiers nemotron-3-nano:4b, mistral:latest and medgemma2:e4b-q4_K_M. Verify installed manifests and upstream licenses before reuse; do not assume these models fit mobile RAM.

Android: Kotlin/Compose animated avatar (reuse original assets only after locating source), optional user-enabled overlay, push-to-talk, local text-to-speech, private SQLite memory, Rust JNI inference backend. Start with in-app avatar; overlay requires explicit Android permission and must not obscure sensitive screens. No always-on microphone by default. One active model, bounded queue, cancellation, thermal and battery limits. Optional Windows remote backend only with explicit opt-in, authentication and encrypted transport; no silent network fallback.

Shared ECOCORE contract: chat, cancel, model status, memory consent and deletion, capability discovery. Model outputs are untrusted suggestions, not executable shell commands. Require user confirmation for destructive actions and sensitive permissions. Rattle remains experimental pending exact upstream identification and ARM64 validation.

Milestones: locate original ECOdot and mobile repositories; recover avatar assets and interface; implement Android app-level prototype; benchmark tiny Spanish-capable GGUF models; integrate Binder service only after validation. PDF export remains isolated from privileged APIs. Status: architecture only; original repositories not yet verified, no APK or ROM built.
