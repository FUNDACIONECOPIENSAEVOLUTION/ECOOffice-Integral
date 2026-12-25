use std::{env, path::Path, process::{Command, ExitCode}};
fn args_for(model: &str, prompt: &str, threads: usize) -> Vec<String> {
    vec!["-m".into(), model.into(), "-p".into(), prompt.into(),
         "-t".into(), threads.clamp(1, 4).to_string(), "-n".into(), "128".into(),
         "-c".into(), "512".into(), "-ngl".into(), "0".into(),
         "--no-conversation".into(), "--no-display-prompt".into()]
}
fn run() -> Result<(), String> {
    let mut args = env::args().skip(1);
    let usage = "Usage: ecoai-portable <trusted llama-cli executable> <local GGUF model> <prompt>";
    let engine = args.next().ok_or(usage)?;
    let model = args.next().ok_or(usage)?;
    let prompt = args.next().ok_or(usage)?;
    if args.next().is_some() || prompt.trim().is_empty() || prompt.len() > 4096 {
        return Err("Invalid prompt or arguments".into());
    }
    if !Path::new(&engine).is_file() || !Path::new(&model).is_file() {
        return Err("Engine and model must be existing local files".into());
    }
    let engine = std::fs::canonicalize(engine).map_err(|e| e.to_string())?;
    let model = std::fs::canonicalize(model).map_err(|e| e.to_string())?;
    let model = model.to_str().ok_or("Non UTF-8 model path")?;
    let threads = std::thread::available_parallelism().map(|n| n.get()).unwrap_or(1);
    let status = Command::new(engine).args(args_for(model, &prompt, threads))
        .status().map_err(|e| e.to_string())?;
    if status.success() { Ok(()) } else { Err(format!("Inference failed: {status}")) }
}
fn main() -> ExitCode {
    match run() {
        Ok(()) => ExitCode::SUCCESS,
        Err(e) => { eprintln!("{e}"); ExitCode::FAILURE }
    }
}
#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn limits_threads_and_preserves_prompt() {
        let a = args_for("model.gguf", "hello; echo test", 32);
        assert_eq!(a[3], "hello; echo test");
        assert_eq!(a[5], "4");
        assert_eq!(a[11], "0");
    }
}
