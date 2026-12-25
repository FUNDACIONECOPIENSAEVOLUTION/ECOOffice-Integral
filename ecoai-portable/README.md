# ECOAI Portable — experimental 0.1

First isolated Rust adapter for ECOOffice. Runs a user-provided trusted llama.cpp llama-cli executable with a local GGUF model, without a shell or automatic downloads. CPU-only, maximum four threads, 512-token context and 128 generated tokens. These limits are defaults, not measured performance guarantees.

Build: cargo build --release
Test: cargo test
Run: cargo run --release -- /path/to/llama-cli /path/to/model.gguf "Escribe un saludo"

Windows: use local executable and model paths. Requires a compatible llama-cli build; flags must be checked against its version. No model or engine is bundled. Do not run untrusted executables or PDFs.

## Roadmap
1. Pin upstream engine version, audit code and model licenses, verify model checksums.
2. Test actual inference on Windows/Linux CPU and record peak RAM, latency and tokens/sec.
3. Add cancellable persistent inference service with bounded queue and local-only access; integrate ECOOffice UI and then ECOAgent/EcoBlend.
4. Evaluate https://github.com/EvanZhouDev/llm.pdf separately. Audit JavaScript and reader support before implementing opt-in offline PDF export. WASM is a browser option, not assumed to work inside PDF readers.
5. Test Spanish models, Android and HTML export. Never execute document-supplied commands.

Status: prototype adapter only; PDF inference, native UI, shared service, Android and benchmarks are not implemented. No upstream code copied.
