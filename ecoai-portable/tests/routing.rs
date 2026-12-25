use ecoai_portable::{Provider, Protocol, RouteError};
#[test]
fn never_fallback_to_cloud() {
    for provider in [Provider::OpenAi, Provider::Gemini, Provider::Claude, Provider::DeepSeek, Provider::Dify, Provider::Ollama] {
        assert_eq!(provider.authorize(false, true), Err(RouteError::Offline));
        assert_eq!(provider.authorize(true, false), Err(RouteError::ConsentRequired));
    }
    assert_eq!(Provider::Local.authorize(false, false), Ok(Protocol::Native));
}
