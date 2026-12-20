use crate::config::ThemeMode;
use ratatui::style::{Color, Modifier, Style};

#[derive(Debug, Clone, Copy)]
pub struct Palette {
    pub bg: Color,
    pub surface: Color,
    pub fg: Color,
    pub muted: Color,
    pub accent: Color,
    pub border: Color,
    pub border_active: Color,
    pub selection_bg: Color,
    pub selection_fg: Color,
    pub highlight_mod: Modifier,
    pub bar_fill: Color,
    pub bar_empty: Color,
}

impl Palette {
    pub fn from_mode(mode: ThemeMode) -> Self {
        match mode {
            // Adaptive uses terminal-native Reset colors + Reversed selection,
            // so it automatically matches Vantablack (#000000/#ffffff), White (#ffffff/#000000),
            // or any other Omarchy terminal theme without hardcoding!
            ThemeMode::Adaptive => Self {
                bg: Color::Reset,
                surface: Color::Reset,
                fg: Color::Reset,
                muted: Color::DarkGray,
                accent: Color::Reset,
                border: Color::DarkGray,
                border_active: Color::Reset,
                selection_bg: Color::Reset,
                selection_fg: Color::Reset,
                highlight_mod: Modifier::REVERSED | Modifier::BOLD,
                bar_fill: Color::Reset,
                bar_empty: Color::DarkGray,
            },
            // Exact colors from ~/.config/omarchy/themes/vantablack/colors.toml
            ThemeMode::Vantablack => Self {
                bg: Color::Rgb(0, 0, 0),            // #000000
                surface: Color::Rgb(9, 9, 9),       // #090909
                fg: Color::Rgb(255, 255, 255),      // #ffffff
                muted: Color::Rgb(122, 122, 122),   // #7a7a7a
                accent: Color::Rgb(206, 206, 206),  // #cecece
                border: Color::Rgb(46, 46, 46),     // #2e2e2e
                border_active: Color::Rgb(255, 255, 255),
                selection_bg: Color::Rgb(26, 26, 26), // #1a1a1a
                selection_fg: Color::Rgb(255, 255, 255),
                highlight_mod: Modifier::BOLD,
                bar_fill: Color::Rgb(255, 255, 255),
                bar_empty: Color::Rgb(46, 46, 46),
            },
            // Exact colors from ~/.config/omarchy/themes/white/shell.toml
            ThemeMode::White => Self {
                bg: Color::Rgb(255, 255, 255),      // #ffffff
                surface: Color::Rgb(245, 245, 245), // #f5f5f5
                fg: Color::Rgb(0, 0, 0),            // #000000
                muted: Color::Rgb(115, 115, 115),   // #737373
                accent: Color::Rgb(42, 42, 42),     // #2a2a2a
                border: Color::Rgb(210, 210, 210),  // #d2d2d2
                border_active: Color::Rgb(0, 0, 0),
                selection_bg: Color::Rgb(228, 228, 228), // #e4e4e4
                selection_fg: Color::Rgb(0, 0, 0),
                highlight_mod: Modifier::BOLD,
                bar_fill: Color::Rgb(0, 0, 0),
                bar_empty: Color::Rgb(210, 210, 210),
            },
        }
    }

    pub fn base(&self) -> Style {
        Style::default().fg(self.fg).bg(self.bg)
    }

    pub fn panel(&self) -> Style {
        Style::default().fg(self.fg).bg(self.surface)
    }

    pub fn muted_style(&self) -> Style {
        Style::default().fg(self.muted)
    }

    pub fn accent_style(&self) -> Style {
        Style::default().fg(self.accent).add_modifier(Modifier::BOLD)
    }

    pub fn selection_style(&self) -> Style {
        Style::default()
            .fg(self.selection_fg)
            .bg(self.selection_bg)
            .add_modifier(self.highlight_mod)
    }

    pub fn border_style(&self, active: bool) -> Style {
        if active {
            Style::default().fg(self.border_active)
        } else {
            Style::default().fg(self.border)
        }
    }
}
