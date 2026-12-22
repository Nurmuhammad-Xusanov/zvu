mod app;
mod cava;
mod config;
mod mpris;
mod player;
mod theme;
mod ui;
mod yandex;

use anyhow::Result;
use app::{App, AsyncMsg};
use config::{AppConfig, ThemeMode};
use crossterm::event::{DisableMouseCapture, EnableMouseCapture, Event, EventStream};
use crossterm::execute;
use crossterm::terminal::{
    disable_raw_mode, enable_raw_mode, EnterAlternateScreen, LeaveAlternateScreen,
};
use futures::StreamExt;
use player::PlayerEvent;
use ratatui::backend::CrosstermBackend;
use ratatui::Terminal;
use ratatui_image::picker::Picker;
use std::io;
use tokio::sync::mpsc;

#[tokio::main]
async fn main() -> Result<()> {
    let mut cfg = AppConfig::load();

    // Optional CLI flag: --theme adaptive|vantablack|white
    let mut args = std::env::args().skip(1);
    while let Some(arg) = args.next() {
        if arg == "--theme" {
            if let Some(val) = args.next() {
                cfg.theme = match val.to_lowercase().as_str() {
                    "vantablack" | "dark" => ThemeMode::Vantablack,
                    "white" | "light" => ThemeMode::White,
                    _ => ThemeMode::Adaptive,
                };
            }
        }
    }

    enable_raw_mode()?;
    let picker = Picker::from_query_stdio().unwrap_or_else(|_| Picker::from_fontsize((8, 16)));

    let (player_tx, mut player_rx) = mpsc::unbounded_channel::<PlayerEvent>();
    let (async_tx, mut async_rx) = mpsc::unbounded_channel::<AsyncMsg>();
    let (mpris_tx, mut mpris_rx) = mpsc::unbounded_channel::<mpris::MprisCmd>();

    let mut mpris = mpris::MprisServer::start(mpris_tx).await;
    let mut app = App::new(cfg, picker, player_tx, async_tx).await?;

    let mut stdout = io::stdout();
    execute!(stdout, EnterAlternateScreen, EnableMouseCapture)?;
    let backend = CrosstermBackend::new(stdout);
    let mut terminal = Terminal::new(backend)?;

    let mut events = EventStream::new();
    let mut cava_rx = app.cava.rx.clone();
    let mut tick = tokio::time::interval(std::time::Duration::from_millis(250));

    loop {
        if let Some(m) = &mut mpris {
            m.update(app.mpris_snapshot()).await;
        }
        terminal.draw(|f| ui::draw(f, &mut app))?;

        if app.should_quit {
            break;
        }

        tokio::select! {
            maybe_ev = events.next() => {
                if let Some(Ok(ev)) = maybe_ev {
                    match ev {
                        Event::Key(key) => app.handle_key(key).await,
                        Event::Mouse(mouse) => app.handle_mouse(mouse).await,
                        Event::Resize(_, _) => {}
                        _ => {}
                    }
                }
            }
            Some(cmd) = mpris_rx.recv() => {
                app.handle_mpris_cmd(cmd).await;
            }
            Some(msg) = async_rx.recv() => {
                app.handle_async_msg(msg).await;
            }
            Some(pev) = player_rx.recv() => {
                app.handle_player_event(pev).await;
            }
            Ok(_) = cava_rx.changed() => {
                // Redraws immediately on next loop iteration at 60fps
            }
            _ = tick.tick() => {
                if !app.paused && app.current_track.is_some() {
                    app.spinner_tick = app.spinner_tick.wrapping_add(1);
                }
            }
        }
    }

    app.player.stop().await;
    disable_raw_mode()?;
    execute!(
        terminal.backend_mut(),
        LeaveAlternateScreen,
        DisableMouseCapture
    )?;
    terminal.show_cursor()?;

    Ok(())
}
