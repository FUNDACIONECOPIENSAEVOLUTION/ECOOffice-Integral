use std::process::Command;

#[test]
fn rejects_missing_arguments() {
    let result = Command::new(env!("CARGO_BIN_EXE_ecoai-portable"))
        .output().expect("launch adapter");
    assert!(!result.status.success());
    assert!(String::from_utf8_lossy(&result.stderr).contains("Usage:"));
}

#[test]
fn rejects_missing_engine_and_model() {
    let result = Command::new(env!("CARGO_BIN_EXE_ecoai-portable"))
        .args(["nonexistent-ecoai-engine", "nonexistent-ecoai-model.gguf", "hola"])
        .output().expect("launch adapter");
    assert!(!result.status.success());
    assert!(String::from_utf8_lossy(&result.stderr).contains("existing local files"));
}

#[test]
fn rejects_oversized_prompt() {
    let result = Command::new(env!("CARGO_BIN_EXE_ecoai-portable"))
        .args(["engine", "model", &"a".repeat(4097)])
        .output().expect("launch adapter");
    assert!(!result.status.success());
    assert!(String::from_utf8_lossy(&result.stderr).contains("Invalid prompt"));
}
