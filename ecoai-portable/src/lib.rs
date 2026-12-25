//! Shared routing policy; no network transport or credentials.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Provider { Local, Ollama, OpenAi, Gemini, Claude, DeepSeek, Dify }
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Protocol { Native, ChatCompletions, Gemini, Anthropic, Dify }
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum RouteError { Offline, ConsentRequired }
impl Provider {
    pub fn protocol(self) -> Protocol {
        match self {
            Self::Local => Protocol::Native,
            Self::Gemini => Protocol::Gemini,
            Self::Claude => Protocol::Anthropic,
            Self::Dify => Protocol::Dify,
            _ => Protocol::ChatCompletions,
        }
    }
    pub fn authorize(self, network_available: bool, remote_consent: bool) -> Result<Protocol, RouteError> {
        if self != Self::Local {
            if !network_available { return Err(RouteError::Offline); }
            if !remote_consent { return Err(RouteError::ConsentRequired); }
        }
        Ok(self.protocol())
    }
}
#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn local_works_offline() {
        assert_eq!(Provider::Local.authorize(false,false), Ok(Protocol::Native));
    }
    #[test]
    fn remote_requires_consent_and_network() {
        for p in [Provider::Ollama,Provider::OpenAi,Provider::Gemini,Provider::Claude,Provider::DeepSeek,Provider::Dify] {
            assert_eq!(p.authorize(false,true),Err(RouteError::Offline));
            assert_eq!(p.authorize(true,false),Err(RouteError::ConsentRequired));
            assert_eq!(p.authorize(true,true),Ok(p.protocol()));
        }
    }
    #[test]
    fn shared_protocol() {
        assert_eq!(Provider::DeepSeek.protocol(),Provider::OpenAi.protocol());
        assert_eq!(Provider::Dify.protocol(),Protocol::Dify);
    }
}
