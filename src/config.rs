use anyhow::Result;
use serde::{Deserialize, Serialize};
use std::fs;
use std::path::PathBuf;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "lowercase")]
pub enum ThemeMode {
    #[default]
    Adaptive,
    Vantablack,
    White,
}

impl ThemeMode {
    pub fn next(self) -> Self {
        match self {
            ThemeMode::Adaptive => ThemeMode::Vantablack,
            ThemeMode::Vantablack => ThemeMode::White,
            ThemeMode::White => ThemeMode::Adaptive,
        }
    }

    pub fn label(self) -> &'static str {
        match self {
            ThemeMode::Adaptive => "Adaptive",
            ThemeMode::Vantablack => "Vantablack",
            ThemeMode::White => "White",
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "lowercase")]
pub enum AudioQuality {
    #[default]
    High,
    Medium,
    Low,
}

impl AudioQuality {
    pub fn next(self) -> Self {
        match self {
            AudioQuality::High => AudioQuality::Medium,
            AudioQuality::Medium => AudioQuality::Low,
            AudioQuality::Low => AudioQuality::High,
        }
    }

    pub fn label(self) -> &'static str {
        match self {
            AudioQuality::High => "High (320k)",
            AudioQuality::Medium => "Med (192k)",
            AudioQuality::Low => "Low (128k)",
        }
    }

    pub fn short(self) -> &'static str {
        match self {
            AudioQuality::High => "320k",
            AudioQuality::Medium => "192k",
            AudioQuality::Low => "128k",
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct AppConfig {
    #[serde(default)]
    pub token: String,
    #[serde(default = "default_volume")]
    pub volume: f64,
    #[serde(default)]
    pub theme: ThemeMode,
    #[serde(default)]
    pub quality: AudioQuality,
    #[serde(default = "default_cava_bars")]
    pub cava_bars: usize,
    #[serde(default = "default_true")]
    pub normalize_audio: bool,
}

fn default_volume() -> f64 {
    80.0
}

fn default_cava_bars() -> usize {
    40
}

fn default_true() -> bool {
    true
}

impl Default for AppConfig {
    fn default() -> Self {
        Self {
            token: String::new(),
            volume: default_volume(),
            theme: ThemeMode::Adaptive,
            quality: AudioQuality::High,
            cava_bars: default_cava_bars(),
            normalize_audio: true,
        }
    }
}

impl AppConfig {
    pub fn config_path() -> PathBuf {
        let base = dirs::config_dir().unwrap_or_else(|| PathBuf::from("."));
        base.join("zvu").join("config.toml")
    }

    pub fn load() -> Self {
        let mut cfg = Self::default();
        let path = Self::config_path();
        if let Ok(raw) = fs::read_to_string(&path) {
            if let Ok(parsed) = toml::from_str::<AppConfig>(&raw) {
                cfg = parsed;
            }
        }

        // Allow env var override
        if let Ok(env_token) = std::env::var("YANDEX_MUSIC_TOKEN") {
            let trimmed = env_token.trim();
            if !trimmed.is_empty() {
                cfg.token = trimmed.to_string();
            }
        }

        // Convenience fallback: check legacy ym-tui / yamusic-tui / yatui config if zvu token is empty
        if cfg.token.is_empty() {
            if let Some(config_dir) = dirs::config_dir() {
                for candidate in ["ym-tui/config.toml", "yatui/config.toml", "yamusic-tui/config.toml"] {
                    let p = config_dir.join(candidate);
                    if let Ok(raw) = fs::read_to_string(p) {
                        if let Ok(val) = toml::from_str::<toml::Value>(&raw) {
                            if let Some(tok) = val.get("token").and_then(|v| v.as_str()) {
                                if !tok.trim().is_empty() {
                                    cfg.token = tok.trim().to_string();
                                    break;
                                }
                            }
                        }
                    }
                }
            }
        }

        cfg
    }

    pub fn save(&self) -> Result<()> {
        let path = Self::config_path();
        if let Some(parent) = path.parent() {
            fs::create_dir_all(parent)?;
        }
        let content = toml::to_string_pretty(self)?;
        fs::write(path, content)?;
        Ok(())
    }
}
