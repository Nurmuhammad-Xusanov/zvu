use crate::cava::CavaStream;
use crate::config::AppConfig;
use crate::mpris::{MprisCmd, MprisSnapshot};
use crate::player::{AudioPlayer, PlayerEvent};
use crate::yandex::{LyricLine, Playlist, Track, YandexClient};
use anyhow::Result;
use crossterm::event::{KeyCode, KeyEvent, KeyModifiers, MouseButton, MouseEvent, MouseEventKind};
use image::DynamicImage;
use ratatui::layout::Rect;
use ratatui::widgets::ListState;
use ratatui_image::picker::Picker;
use ratatui_image::protocol::StatefulProtocol;
use std::sync::Arc;
use tokio::sync::mpsc;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Tab {
    MyWave,
    Liked,
    Playlists,
    Search,
    Queue,
}

impl Tab {
    pub const ALL: [Tab; 5] = [
        Tab::MyWave,
        Tab::Liked,
        Tab::Playlists,
        Tab::Search,
        Tab::Queue,
    ];

    pub fn title(self) -> &'static str {
        match self {
            Tab::MyWave => "1 My Wave",
            Tab::Liked => "2 Liked",
            Tab::Playlists => "3 Playlists",
            Tab::Search => "4 Search",
            Tab::Queue => "5 Queue",
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum RepeatMode {
    Off,
    All,
    One,
}

impl RepeatMode {
    pub fn next(self) -> Self {
        match self {
            RepeatMode::Off => RepeatMode::All,
            RepeatMode::All => RepeatMode::One,
            RepeatMode::One => RepeatMode::Off,
        }
    }

    pub fn label(self) -> &'static str {
        match self {
            RepeatMode::Off => "Off",
            RepeatMode::All => "All",
            RepeatMode::One => "One",
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum CavaStyle {
    BarsPeaks,
    MirroredWave,
    Blocks,
}

impl CavaStyle {
    pub fn next(self) -> Self {
        match self {
            CavaStyle::BarsPeaks => CavaStyle::MirroredWave,
            CavaStyle::MirroredWave => CavaStyle::Blocks,
            CavaStyle::Blocks => CavaStyle::BarsPeaks,
        }
    }

    pub fn label(self) -> &'static str {
        match self {
            CavaStyle::BarsPeaks => "Peaks",
            CavaStyle::MirroredWave => "Mirror",
            CavaStyle::Blocks => "Blocks",
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum InputMode {
    Normal,
    Search,
    Filter,
    TokenEntry,
}

pub enum AsyncMsg {
    Connected(Result<YandexClient, String>),
    WaveLoaded {
        batch_id: String,
        tracks: Vec<Track>,
        append: bool,
    },
    WaveError(String),
    LikedLoaded(Vec<Track>),
    PlaylistsLoaded(Vec<Playlist>),
    PlaylistTracksLoaded(Vec<Track>),
    SearchResults(Vec<Track>),
    StreamReady {
        track: Track,
        url: String,
        quality_label: String,
    },
    LyricsLoaded {
        track_id: String,
        lines: Vec<LyricLine>,
    },
    CoverLoaded {
        track_id: String,
        img: DynamicImage,
    },
    LikeToggled {
        track_id: String,
        liked: bool,
    },
    Status(String),
}

#[derive(Debug, Clone, Copy, Default)]
pub struct PlayerBarRects {
    pub prev: Rect,
    pub play: Rect,
    pub next: Rect,
    pub seek: Rect,
}

impl PlayerBarRects {
    pub fn contains(rect: Rect, col: u16, row: u16) -> bool {
        rect.width > 0
            && rect.height > 0
            && col >= rect.x
            && col < rect.x.saturating_add(rect.width)
            && row >= rect.y
            && row < rect.y.saturating_add(rect.height)
    }
}

pub struct App {
    pub config: AppConfig,
    pub client: Option<Arc<YandexClient>>,
    pub player: AudioPlayer,
    pub cava: CavaStream,

    pub active_tab: Tab,
    pub input_mode: InputMode,
    pub input_buffer: String,
    pub filter_query: String,

    pub wave_tracks: Vec<Track>,
    pub wave_batch_id: String,
    pub wave_fetching: bool,
    pub liked_tracks: Vec<Track>,
    pub playlists: Vec<Playlist>,
    pub active_playlist_tracks: Option<Vec<Track>>,
    pub active_playlist_title: String,
    pub search_results: Vec<Track>,
    pub queue: Vec<Track>,
    pub queue_index: Option<usize>,

    pub list_state: ListState,
    pub current_track: Option<Track>,
    pub current_quality: String,
    pub picker: Picker,
    pub current_cover: Option<StatefulProtocol>,
    pub lyrics: Vec<LyricLine>,
    pub pos_secs: f64,
    pub duration_secs: f64,
    pub paused: bool,
    pub shuffle: bool,
    pub repeat: RepeatMode,
    pub cava_style: CavaStyle,
    pub lyrics_focus: bool,
    pub show_help: bool,
    pub spinner_tick: usize,
    pub status_msg: String,
    pub should_quit: bool,
    pub player_rects: PlayerBarRects,

    pub async_tx: mpsc::UnboundedSender<AsyncMsg>,
}

impl App {
    pub async fn new(
        config: AppConfig,
        picker: Picker,
        player_tx: mpsc::UnboundedSender<PlayerEvent>,
        async_tx: mpsc::UnboundedSender<AsyncMsg>,
    ) -> Result<Self> {
        let player = AudioPlayer::spawn(config.volume, player_tx).await?;
        let cava = CavaStream::start(config.cava_bars);

        let input_mode = if config.token.is_empty() {
            InputMode::TokenEntry
        } else {
            InputMode::Normal
        };

        let mut list_state = ListState::default();
        list_state.select(Some(0));

        let app = Self {
            config,
            client: None,
            player,
            cava,
            active_tab: Tab::MyWave,
            input_mode,
            input_buffer: String::new(),
            filter_query: String::new(),
            wave_tracks: Vec::new(),
            wave_batch_id: String::new(),
            wave_fetching: false,
            liked_tracks: Vec::new(),
            playlists: Vec::new(),
            active_playlist_tracks: None,
            active_playlist_title: String::new(),
            search_results: Vec::new(),
            queue: Vec::new(),
            queue_index: None,
            list_state,
            current_track: None,
            current_quality: String::new(),
            picker,
            current_cover: None,
            lyrics: Vec::new(),
            pos_secs: 0.0,
            duration_secs: 0.0,
            paused: false,
            shuffle: false,
            repeat: RepeatMode::Off,
            cava_style: CavaStyle::BarsPeaks,
            lyrics_focus: false,
            show_help: false,
            spinner_tick: 0,
            status_msg: "Connecting to Yandex Music...".to_string(),
            should_quit: false,
            player_rects: PlayerBarRects::default(),
            async_tx,
        };

        if !app.config.token.is_empty() {
            app.connect_with_token(app.config.token.clone());
        } else {
            // Will show token entry modal
        }

        Ok(app)
    }

    pub fn connect_with_token(&self, token: String) {
        let tx = self.async_tx.clone();
        tokio::spawn(async move {
            match YandexClient::connect(&token).await {
                Ok(client) => {
                    let _ = tx.send(AsyncMsg::Connected(Ok(client)));
                }
                Err(e) => {
                    let _ = tx.send(AsyncMsg::Connected(Err(e.to_string())));
                }
            }
        });
    }

    pub fn load_initial_data(&self) {
        let Some(client) = &self.client else { return };

        // Load My Wave
        let c1 = client.clone();
        let tx1 = self.async_tx.clone();
        tokio::spawn(async move {
            match c1.get_my_wave(None).await {
                Ok(batch) => {
                    let _ = tx1.send(AsyncMsg::WaveLoaded {
                        batch_id: batch.batch_id,
                        tracks: batch.tracks,
                        append: false,
                    });
                }
                Err(e) => {
                    let _ = tx1.send(AsyncMsg::Status(format!("Wave error: {e}")));
                }
            }
        });

        // Load Liked tracks
        let c2 = client.clone();
        let tx2 = self.async_tx.clone();
        tokio::spawn(async move {
            if let Ok(tracks) = c2.get_liked_tracks().await {
                let _ = tx2.send(AsyncMsg::LikedLoaded(tracks));
            }
        });

        // Load Playlists
        let c3 = client.clone();
        let tx3 = self.async_tx.clone();
        tokio::spawn(async move {
            if let Ok(playlists) = c3.get_playlists().await {
                let _ = tx3.send(AsyncMsg::PlaylistsLoaded(playlists));
            }
        });
    }

    pub fn visible_tracks(&self) -> Vec<&Track> {
        let base: Vec<&Track> = match self.active_tab {
            Tab::MyWave => self.wave_tracks.iter().collect(),
            Tab::Liked => self.liked_tracks.iter().collect(),
            Tab::Playlists => {
                if let Some(tracks) = &self.active_playlist_tracks {
                    tracks.iter().collect()
                } else {
                    Vec::new()
                }
            }
            Tab::Search => self.search_results.iter().collect(),
            Tab::Queue => self.queue.iter().collect(),
        };

        if self.filter_query.is_empty() {
            base
        } else {
            let q = self.filter_query.to_lowercase();
            base.into_iter()
                .filter(|t| {
                    t.title.to_lowercase().contains(&q) || t.artists.to_lowercase().contains(&q)
                })
                .collect()
        }
    }

    pub fn current_list_len(&self) -> usize {
        if self.active_tab == Tab::Playlists && self.active_playlist_tracks.is_none() {
            if self.filter_query.is_empty() {
                self.playlists.len()
            } else {
                let q = self.filter_query.to_lowercase();
                self.playlists
                    .iter()
                    .filter(|p| p.title.to_lowercase().contains(&q))
                    .count()
            }
        } else {
            self.visible_tracks().len()
        }
    }

    pub fn move_selection(&mut self, delta: isize) {
        let len = self.current_list_len();
        if len == 0 {
            self.list_state.select(None);
            return;
        }
        let cur = self.list_state.selected().unwrap_or(0) as isize;
        let next = (cur + delta).clamp(0, (len - 1) as isize) as usize;
        self.list_state.select(Some(next));
    }

    pub async fn handle_key(&mut self, key: KeyEvent) {
        if key.code == KeyCode::Char('c') && key.modifiers.contains(KeyModifiers::CONTROL) {
            self.should_quit = true;
            return;
        }

        match self.input_mode {
            InputMode::TokenEntry => {
                self.handle_token_key(key);
                return;
            }
            InputMode::Search => {
                self.handle_search_key(key);
                return;
            }
            InputMode::Filter => {
                self.handle_filter_key(key);
                return;
            }
            InputMode::Normal => {}
        }

        if self.show_help {
            match key.code {
                KeyCode::Char('h') | KeyCode::Char('?') | KeyCode::Esc | KeyCode::Enter | KeyCode::Char('q') => {
                    self.show_help = false;
                }
                _ => {}
            }
            return;
        }

        match key.code {
            KeyCode::Char('q') => {
                self.should_quit = true;
            }
            KeyCode::Char('h') | KeyCode::Char('?') => {
                self.show_help = true;
            }
            KeyCode::Char('1') => self.switch_tab(Tab::MyWave),
            KeyCode::Char('2') => self.switch_tab(Tab::Liked),
            KeyCode::Char('3') => self.switch_tab(Tab::Playlists),
            KeyCode::Char('4') => self.switch_tab(Tab::Search),
            KeyCode::Char('5') => self.switch_tab(Tab::Queue),
            KeyCode::Tab => {
                let idx = Tab::ALL
                    .iter()
                    .position(|t| *t == self.active_tab)
                    .unwrap_or(0);
                self.switch_tab(Tab::ALL[(idx + 1) % Tab::ALL.len()]);
            }
            KeyCode::BackTab => {
                let idx = Tab::ALL
                    .iter()
                    .position(|t| *t == self.active_tab)
                    .unwrap_or(0);
                self.switch_tab(Tab::ALL[(idx + Tab::ALL.len() - 1) % Tab::ALL.len()]);
            }
            KeyCode::Char('j') | KeyCode::Down => self.move_selection(1),
            KeyCode::Char('k') | KeyCode::Up => self.move_selection(-1),
            KeyCode::Char('g') => {
                if self.current_list_len() > 0 {
                    self.list_state.select(Some(0));
                }
            }
            KeyCode::Char('G') => {
                let len = self.current_list_len();
                if len > 0 {
                    self.list_state.select(Some(len - 1));
                }
            }
            KeyCode::Enter => self.activate_selected().await,
            KeyCode::Backspace | KeyCode::Esc => {
                if !self.filter_query.is_empty() {
                    self.filter_query.clear();
                    self.list_state.select(Some(0));
                } else if self.active_tab == Tab::Playlists && self.active_playlist_tracks.is_some()
                {
                    self.active_playlist_tracks = None;
                    self.active_playlist_title.clear();
                    self.list_state.select(Some(0));
                }
            }
            KeyCode::Char(' ') => {
                self.paused = !self.paused;
                self.player.set_pause(self.paused).await;
            }
            KeyCode::Char('n') => self.play_next().await,
            KeyCode::Char('p') => self.play_prev().await,
            KeyCode::Char('l') | KeyCode::Right => self.player.seek_relative(5.0).await,
            KeyCode::Left => self.player.seek_relative(-5.0).await,
            KeyCode::Char('+') | KeyCode::Char('=') => {
                self.config.volume = (self.config.volume + 5.0).min(130.0);
                self.player.set_volume(self.config.volume).await;
                let _ = self.config.save();
            }
            KeyCode::Char('-') | KeyCode::Char('_') => {
                self.config.volume = (self.config.volume - 5.0).max(0.0);
                self.player.set_volume(self.config.volume).await;
                let _ = self.config.save();
            }
            KeyCode::Char('f') => self.toggle_like_current(),
            KeyCode::Char('d') => self.download_current_track(),
            KeyCode::Char('a') => self.enqueue_selected(),
            KeyCode::Char('s') => {
                self.shuffle = !self.shuffle;
                self.status_msg = format!("Shuffle: {}", if self.shuffle { "On" } else { "Off" });
            }
            KeyCode::Char('S') | KeyCode::Char('x') => {
                self.shuffle_play_current_list();
            }
            KeyCode::Char('r') => {
                self.repeat = self.repeat.next();
                self.status_msg = format!("Repeat: {}", self.repeat.label());
            }
            KeyCode::Char('t') => {
                self.config.theme = self.config.theme.next();
                let _ = self.config.save();
                self.status_msg = format!("Theme: {}", self.config.theme.label());
            }
            KeyCode::Char('Q') => {
                self.config.quality = self.config.quality.next();
                let _ = self.config.save();
                self.status_msg = format!("Audio Quality: {} (applies on next track)", self.config.quality.label());
            }
            KeyCode::Char('v') => {
                self.cava_style = self.cava_style.next();
                self.status_msg = format!("Visualizer: {}", self.cava_style.label());
            }
            KeyCode::Char('L') | KeyCode::Char('z') => {
                self.lyrics_focus = !self.lyrics_focus;
                self.status_msg = if self.lyrics_focus {
                    "Lyrics Focus Mode: On (L/z to exit)".to_string()
                } else {
                    "Lyrics Focus Mode: Off".to_string()
                };
            }
            KeyCode::Char('w') => {
                self.refresh_wave();
            }
            KeyCode::Char('/') => {
                if self.active_tab == Tab::Search {
                    self.input_mode = InputMode::Search;
                    self.input_buffer.clear();
                } else {
                    self.input_mode = InputMode::Filter;
                    self.input_buffer = self.filter_query.clone();
                }
            }
            _ => {}
        }
    }

    fn handle_token_key(&mut self, key: KeyEvent) {
        match key.code {
            KeyCode::Esc => {
                if !self.config.token.is_empty() {
                    self.input_mode = InputMode::Normal;
                } else {
                    self.should_quit = true;
                }
            }
            KeyCode::Enter => {
                let tok = self.input_buffer.trim().to_string();
                if !tok.is_empty() {
                    self.config.token = tok.clone();
                    let _ = self.config.save();
                    self.input_mode = InputMode::Normal;
                    self.status_msg = "Verifying token...".to_string();
                    self.connect_with_token(tok);
                }
            }
            KeyCode::Backspace => {
                self.input_buffer.pop();
            }
            KeyCode::Char(c) => {
                self.input_buffer.push(c);
            }
            _ => {}
        }
    }

    fn handle_search_key(&mut self, key: KeyEvent) {
        match key.code {
            KeyCode::Esc => {
                self.input_mode = InputMode::Normal;
            }
            KeyCode::Tab => {
                self.input_mode = InputMode::Normal;
                let idx = Tab::ALL
                    .iter()
                    .position(|t| *t == self.active_tab)
                    .unwrap_or(0);
                self.switch_tab(Tab::ALL[(idx + 1) % Tab::ALL.len()]);
            }
            KeyCode::BackTab => {
                self.input_mode = InputMode::Normal;
                let idx = Tab::ALL
                    .iter()
                    .position(|t| *t == self.active_tab)
                    .unwrap_or(0);
                self.switch_tab(Tab::ALL[(idx + Tab::ALL.len() - 1) % Tab::ALL.len()]);
            }
            KeyCode::Enter => {
                let query = self.input_buffer.trim().to_string();
                self.input_mode = InputMode::Normal;
                if !query.is_empty() {
                    if let Some(client) = &self.client {
                        self.status_msg = format!("Searching '{query}'...");
                        let c = client.clone();
                        let tx = self.async_tx.clone();
                        tokio::spawn(async move {
                            match c.search(&query).await {
                                Ok(tracks) => {
                                    let _ = tx.send(AsyncMsg::SearchResults(tracks));
                                }
                                Err(e) => {
                                    let _ = tx.send(AsyncMsg::Status(format!("Search error: {e}")));
                                }
                            }
                        });
                    }
                }
            }
            KeyCode::Backspace => {
                self.input_buffer.pop();
            }
            KeyCode::Char(c) => {
                self.input_buffer.push(c);
            }
            _ => {}
        }
    }

    fn handle_filter_key(&mut self, key: KeyEvent) {
        match key.code {
            KeyCode::Esc | KeyCode::Enter => {
                self.input_mode = InputMode::Normal;
            }
            KeyCode::Tab => {
                self.input_mode = InputMode::Normal;
                let idx = Tab::ALL
                    .iter()
                    .position(|t| *t == self.active_tab)
                    .unwrap_or(0);
                self.switch_tab(Tab::ALL[(idx + 1) % Tab::ALL.len()]);
            }
            KeyCode::Backspace => {
                self.input_buffer.pop();
                self.filter_query = self.input_buffer.clone();
                self.list_state.select(Some(0));
            }
            KeyCode::Char(c) => {
                self.input_buffer.push(c);
                self.filter_query = self.input_buffer.clone();
                self.list_state.select(Some(0));
            }
            _ => {}
        }
    }

    pub async fn handle_mouse(&mut self, mouse: MouseEvent) {
        match mouse.kind {
            MouseEventKind::ScrollDown => self.move_selection(2),
            MouseEventKind::ScrollUp => self.move_selection(-2),
            MouseEventKind::Down(MouseButton::Left) => {
                let col = mouse.column;
                let row = mouse.row;
                if PlayerBarRects::contains(self.player_rects.prev, col, row) {
                    self.play_prev().await;
                } else if PlayerBarRects::contains(self.player_rects.play, col, row) {
                    if self.current_track.is_some() {
                        self.paused = !self.paused;
                        self.player.set_pause(self.paused).await;
                    } else {
                        self.activate_selected().await;
                    }
                } else if PlayerBarRects::contains(self.player_rects.next, col, row) {
                    self.play_next().await;
                } else if PlayerBarRects::contains(self.player_rects.seek, col, row)
                    && self.duration_secs > 0.0
                {
                    let denom = self.player_rects.seek.width.saturating_sub(1).max(1) as f64;
                    let rel = col.saturating_sub(self.player_rects.seek.x) as f64;
                    let ratio = (rel / denom).clamp(0.0, 1.0);
                    let target = ratio * self.duration_secs;
                    let delta = target - self.pos_secs;
                    self.player.seek_relative(delta).await;
                }
            }
            _ => {}
        }
    }

    pub fn switch_tab(&mut self, tab: Tab) {
        self.active_tab = tab;
        self.filter_query.clear();
        self.list_state.select(Some(0));
        if tab == Tab::Search && self.search_results.is_empty() {
            self.input_mode = InputMode::Search;
            self.input_buffer.clear();
        }
    }

    async fn activate_selected(&mut self) {
        let Some(selected) = self.list_state.selected() else {
            return;
        };

        if self.active_tab == Tab::Playlists && self.active_playlist_tracks.is_none() {
            let filtered: Vec<Playlist> = if self.filter_query.is_empty() {
                self.playlists.clone()
            } else {
                let q = self.filter_query.to_lowercase();
                self.playlists
                    .iter()
                    .filter(|p| p.title.to_lowercase().contains(&q))
                    .cloned()
                    .collect()
            };
            if let Some(pl) = filtered.get(selected) {
                self.active_playlist_title = pl.title.clone();
                self.status_msg = format!("Loading playlist '{}'...", pl.title);
                if let Some(client) = &self.client {
                    let c = client.clone();
                    let tx = self.async_tx.clone();
                    let uid = pl.owner_uid;
                    let kind = pl.kind;
                    tokio::spawn(async move {
                        match c.get_playlist_tracks(uid, kind).await {
                            Ok(tracks) => {
                                let _ = tx.send(AsyncMsg::PlaylistTracksLoaded(tracks));
                            }
                            Err(e) => {
                                let _ = tx.send(AsyncMsg::Status(format!("Playlist error: {e}")));
                            }
                        }
                    });
                }
            }
            return;
        }

        let tracks: Vec<Track> = self.visible_tracks().into_iter().cloned().collect();
        if tracks.is_empty() || selected >= tracks.len() {
            return;
        }

        if self.active_tab != Tab::Queue {
            self.queue = tracks.clone();
            self.queue_index = Some(selected);
        } else {
            self.queue_index = Some(selected);
        }

        let track = tracks[selected].clone();
        self.start_track(track);
    }

    fn shuffle_play_current_list(&mut self) {
        let mut tracks: Vec<Track> = self.visible_tracks().into_iter().cloned().collect();
        if tracks.is_empty() {
            return;
        }
        // Fast deterministic-free Fisher-Yates shuffle using subsec_nanos seed
        let mut seed = std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .unwrap_or_default()
            .as_nanos() as u64;
        for i in (1..tracks.len()).rev() {
            seed = seed.wrapping_mul(6364136223846793005).wrapping_add(1442695040888963407);
            let j = (seed as usize) % (i + 1);
            tracks.swap(i, j);
        }
        self.shuffle = true;
        self.queue = tracks;
        self.queue_index = Some(0);
        let first = self.queue[0].clone();
        self.start_track(first);
        self.status_msg = format!("🔀 Shuffle playing ({} tracks)", self.queue.len());
    }

    fn enqueue_selected(&mut self) {
        let Some(selected) = self.list_state.selected() else {
            return;
        };
        let tracks: Vec<Track> = self.visible_tracks().into_iter().cloned().collect();
        if let Some(track) = tracks.get(selected) {
            self.queue.push(track.clone());
            self.status_msg = format!("Added to queue: {}", track.title);
        }
    }

    pub fn start_track(&mut self, track: Track) {
        let Some(client) = &self.client else { return };
        self.status_msg = format!("Loading {}...", track.title);
        self.current_track = Some(track.clone());
        self.current_cover = None;
        self.lyrics.clear();
        self.pos_secs = 0.0;
        self.duration_secs = track.duration_secs() as f64;
        self.paused = false;

        let c = client.clone();
        let tx = self.async_tx.clone();
        let track_id = track.id.clone();

        // Fetch stream URL
        let c_stream = c.clone();
        let tx_stream = tx.clone();
        let t_clone = track.clone();
        let qual = self.config.quality;
        tokio::spawn(async move {
            match c_stream.get_stream_url(&t_clone.id, qual).await {
                Ok((url, quality_label)) => {
                    let _ = tx_stream.send(AsyncMsg::StreamReady {
                        track: t_clone,
                        url,
                        quality_label,
                    });
                }
                Err(e) => {
                    let _ = tx_stream.send(AsyncMsg::Status(format!("Stream error: {e}")));
                }
            }
        });

        // Fetch lyrics in parallel
        let c_lyr = c.clone();
        let tx_lyr = tx.clone();
        let tid_lyr = track_id.clone();
        let artist_lyr = track.artists.clone();
        let title_lyr = track.title.clone();
        tokio::spawn(async move {
            let lines = c_lyr.get_lyrics(&tid_lyr, &artist_lyr, &title_lyr).await;
            let _ = tx_lyr.send(AsyncMsg::LyricsLoaded {
                track_id: tid_lyr,
                lines,
            });
        });

        // Fetch album cover art in parallel
        if let Some(cover_url) = track.cover_url {
            tokio::spawn(async move {
                if let Some(img) = c.fetch_cover_image(&cover_url).await {
                    let _ = tx.send(AsyncMsg::CoverLoaded { track_id, img });
                }
            });
        }
    }

    pub async fn play_next(&mut self) {
        self.play_next_with_reason("skip").await;
    }

    async fn play_next_with_reason(&mut self, feedback_event: &str) {
        if self.queue.is_empty() {
            return;
        }

        // Send rotor feedback for the track we are leaving in My Wave
        if let (Some(client), Some(prev), true) = (
            &self.client,
            &self.current_track,
            !self.wave_batch_id.is_empty(),
        ) {
            let c = client.clone();
            let bid = self.wave_batch_id.clone();
            let tid = prev.id.clone();
            let played = self.pos_secs;
            let ev = feedback_event.to_string();
            tokio::spawn(async move {
                c.send_rotor_feedback(&bid, &ev, &tid, played).await;
            });
        }

        if self.repeat == RepeatMode::One {
            if let Some(t) = self.current_track.clone() {
                self.start_track(t);
                return;
            }
        }

        let cur = self.queue_index.unwrap_or(0);
        let next_idx = if self.shuffle && self.queue.len() > 1 {
            let now = std::time::SystemTime::now()
                .duration_since(std::time::UNIX_EPOCH)
                .unwrap_or_default()
                .subsec_nanos() as usize;
            let candidate = now % self.queue.len();
            if candidate == cur {
                (candidate + 1) % self.queue.len()
            } else {
                candidate
            }
        } else if cur + 1 < self.queue.len() {
            cur + 1
        } else if self.repeat == RepeatMode::All {
            0
        } else {
            if self.active_tab == Tab::MyWave {
                self.fetch_more_wave();
            }
            return;
        };

        self.queue_index = Some(next_idx);
        let track = self.queue[next_idx].clone();
        self.start_track(track);

        // If we're near the end of My Wave, fetch more tracks seamlessly
        if self.active_tab == Tab::MyWave && next_idx + 3 >= self.queue.len() {
            self.fetch_more_wave();
        }
    }

    pub async fn play_prev(&mut self) {
        if self.queue.is_empty() {
            return;
        }
        if self.pos_secs > 4.0 {
            self.player.seek_relative(-self.pos_secs).await;
            return;
        }
        let cur = self.queue_index.unwrap_or(0);
        let prev_idx = if cur > 0 {
            cur - 1
        } else {
            self.queue.len() - 1
        };
        self.queue_index = Some(prev_idx);
        let track = self.queue[prev_idx].clone();
        self.start_track(track);
    }

    fn refresh_wave(&mut self) {
        let Some(client) = &self.client else { return };
        self.wave_fetching = true;
        self.status_msg = "Refreshing My Wave...".to_string();
        let c = client.clone();
        let tx = self.async_tx.clone();
        tokio::spawn(async move {
            match c.get_my_wave(None).await {
                Ok(batch) => {
                    let _ = tx.send(AsyncMsg::WaveLoaded {
                        batch_id: batch.batch_id,
                        tracks: batch.tracks,
                        append: false,
                    });
                }
                Err(e) => {
                    let _ = tx.send(AsyncMsg::WaveError(format!("Wave error: {e}")));
                }
            }
        });
    }

    fn fetch_more_wave(&mut self) {
        if self.wave_fetching {
            return;
        }
        let Some(client) = &self.client else { return };
        self.wave_fetching = true;
        let last_id = self
            .current_track
            .as_ref()
            .map(|t| t.id.clone())
            .or_else(|| self.wave_tracks.last().map(|t| t.id.clone()));
        let c = client.clone();
        let tx = self.async_tx.clone();
        tokio::spawn(async move {
            match c.get_my_wave(last_id.as_deref()).await {
                Ok(batch) => {
                    let _ = tx.send(AsyncMsg::WaveLoaded {
                        batch_id: batch.batch_id,
                        tracks: batch.tracks,
                        append: true,
                    });
                }
                Err(e) => {
                    let _ = tx.send(AsyncMsg::WaveError(format!("Wave error: {e}")));
                }
            }
        });
    }

    fn download_current_track(&mut self) {
        let Some(client) = &self.client else { return };
        let track = self.current_track.clone().or_else(|| {
            let idx = self.list_state.selected()?;
            self.visible_tracks().get(idx).copied().cloned()
        });
        let Some(track) = track else { return };

        let quality = self.config.quality;
        self.status_msg = format!("Downloading {}...", track.title);
        let c = client.clone();
        let tx = self.async_tx.clone();

        tokio::spawn(async move {
            let (url, quality_label) = match c.get_stream_url(&track.id, quality).await {
                Ok(res) => res,
                Err(e) => {
                    let _ = tx.send(AsyncMsg::Status(format!("Download error: {e}")));
                    return;
                }
            };
            let bytes = match c.download_bytes(&url).await {
                Ok(b) => b,
                Err(e) => {
                    let _ = tx.send(AsyncMsg::Status(format!("Download error: {e}")));
                    return;
                }
            };

            let ext = if quality_label.starts_with("FLAC") {
                "flac"
            } else if quality_label.starts_with("AAC") {
                "m4a"
            } else {
                "mp3"
            };
            let base = dirs::audio_dir()
                .or_else(dirs::download_dir)
                .unwrap_or_else(|| std::path::PathBuf::from("."))
                .join("zvu");
            if let Err(e) = std::fs::create_dir_all(&base) {
                let _ = tx.send(AsyncMsg::Status(format!("Folder error: {e}")));
                return;
            }
            let raw_name = format!("{} - {}", track.artists, track.title);
            let safe_name: String = raw_name
                .chars()
                .map(|ch| match ch {
                    '/' | '\\' | ':' | '*' | '?' | '"' | '<' | '>' | '|' => '_',
                    _ => ch,
                })
                .collect();
            let path = base.join(format!("{}.{}", safe_name.trim(), ext));
            match std::fs::write(&path, bytes) {
                Ok(_) => {
                    let _ = tx.send(AsyncMsg::Status(format!(
                        "Saved ({quality_label}): {}",
                        path.display()
                    )));
                }
                Err(e) => {
                    let _ = tx.send(AsyncMsg::Status(format!("Save error: {e}")));
                }
            }
        });
    }

    fn toggle_like_current(&self) {
        let Some(client) = &self.client else { return };
        let Some(track) = &self.current_track else {
            return;
        };
        let target_like = !track.liked;
        let track_id = track.id.clone();
        let c = client.clone();
        let tx = self.async_tx.clone();
        tokio::spawn(async move {
            if c.like_track(&track_id, target_like).await.is_ok() {
                let _ = tx.send(AsyncMsg::LikeToggled {
                    track_id,
                    liked: target_like,
                });
            }
        });
    }

    pub async fn handle_async_msg(&mut self, msg: AsyncMsg) {
        match msg {
            AsyncMsg::Connected(Ok(client)) => {
                self.status_msg = format!("Connected as {}", client.user_name);
                self.client = Some(Arc::new(client));
                self.load_initial_data();
            }
            AsyncMsg::Connected(Err(err)) => {
                self.status_msg = format!("Auth failed: {err}");
                self.input_mode = InputMode::TokenEntry;
                self.input_buffer.clear();
            }
            AsyncMsg::WaveLoaded {
                batch_id,
                tracks,
                append,
            } => {
                self.wave_fetching = false;
                self.wave_batch_id = batch_id;
                if append {
                    let mut seen: std::collections::HashSet<String> = self
                        .wave_tracks
                        .iter()
                        .map(|t| t.id.clone())
                        .collect();
                    let new_wave_tracks: Vec<Track> = tracks
                        .into_iter()
                        .filter(|t| seen.insert(t.id.clone()))
                        .collect();
                    self.wave_tracks.extend(new_wave_tracks.clone());

                    if self.active_tab == Tab::MyWave {
                        let mut queue_seen: std::collections::HashSet<String> = self
                            .queue
                            .iter()
                            .map(|t| t.id.clone())
                            .collect();
                        let new_queue_tracks: Vec<Track> = new_wave_tracks
                            .into_iter()
                            .filter(|t| queue_seen.insert(t.id.clone()))
                            .collect();
                        self.queue.extend(new_queue_tracks);
                    }
                } else {
                    let mut seen = std::collections::HashSet::new();
                    self.wave_tracks = tracks
                        .into_iter()
                        .filter(|t| seen.insert(t.id.clone()))
                        .collect();
                    self.status_msg = "My Wave ready".to_string();
                }
            }
            AsyncMsg::WaveError(msg) => {
                self.wave_fetching = false;
                self.status_msg = msg;
            }
            AsyncMsg::LikedLoaded(tracks) => {
                self.liked_tracks = tracks;
            }
            AsyncMsg::PlaylistsLoaded(playlists) => {
                self.playlists = playlists;
            }
            AsyncMsg::PlaylistTracksLoaded(tracks) => {
                self.active_playlist_tracks = Some(tracks);
                self.list_state.select(Some(0));
                self.status_msg = format!("Playlist: {}", self.active_playlist_title);
            }
            AsyncMsg::SearchResults(tracks) => {
                self.search_results = tracks;
                self.list_state.select(Some(0));
                self.status_msg = format!("Found {} tracks", self.search_results.len());
            }
            AsyncMsg::StreamReady {
                track,
                url,
                quality_label,
            } => {
                self.player.play_url(&url).await;
                self.paused = false;
                self.current_quality = quality_label;
                self.status_msg = format!("▶ {} — {}", track.title, track.artists);

                if let (Some(client), true) = (&self.client, !self.wave_batch_id.is_empty()) {
                    let c = client.clone();
                    let bid = self.wave_batch_id.clone();
                    let tid = track.id.clone();
                    tokio::spawn(async move {
                        c.send_rotor_feedback(&bid, "trackStarted", &tid, 0.0).await;
                    });
                }
            }
            AsyncMsg::LyricsLoaded { track_id, lines } => {
                if self
                    .current_track
                    .as_ref()
                    .is_some_and(|t| t.id == track_id)
                {
                    self.lyrics = lines;
                }
            }
            AsyncMsg::CoverLoaded { track_id, img } => {
                if self
                    .current_track
                    .as_ref()
                    .is_some_and(|t| t.id == track_id)
                {
                    self.current_cover = Some(self.picker.new_resize_protocol(img));
                }
            }
            AsyncMsg::LikeToggled { track_id, liked } => {
                if let Some(t) = &mut self.current_track {
                    if t.id == track_id {
                        t.liked = liked;
                    }
                }
                for t in &mut self.wave_tracks {
                    if t.id == track_id {
                        t.liked = liked;
                    }
                }
                self.status_msg = if liked {
                    "♥ Added to Liked".to_string()
                } else {
                    "♡ Removed from Liked".to_string()
                };
            }
            AsyncMsg::Status(s) => {
                self.status_msg = s;
            }
        }
    }

    pub async fn handle_player_event(&mut self, ev: PlayerEvent) {
        match ev {
            PlayerEvent::Progress {
                pos_secs,
                duration_secs,
                paused,
            } => {
                self.pos_secs = pos_secs;
                if duration_secs > 0.0 {
                    self.duration_secs = duration_secs;
                }
                self.paused = paused;
            }
            PlayerEvent::TrackEnded => {
                self.play_next_with_reason("trackFinished").await;
            }
            PlayerEvent::Error(e) => {
                self.status_msg = e;
            }
        }
    }

    pub fn mpris_snapshot(&self) -> MprisSnapshot {
        let has_track = self.current_track.is_some();
        let has_queue = !self.queue.is_empty();
        let playback_status = if !has_track {
            "Stopped"
        } else if self.paused {
            "Paused"
        } else {
            "Playing"
        };
        let loop_status = match self.repeat {
            RepeatMode::Off => "None",
            RepeatMode::All => "Playlist",
            RepeatMode::One => "Track",
        };
        let (track_id, title, artist, album, art_url) = match &self.current_track {
            Some(t) => (
                Some(t.id.clone()),
                t.title.clone(),
                t.artists.clone(),
                t.album.clone(),
                t.cover_url.clone(),
            ),
            None => (None, String::new(), String::new(), String::new(), None),
        };
        MprisSnapshot {
            playback_status,
            loop_status,
            shuffle: self.shuffle,
            volume: (self.config.volume / 100.0).clamp(0.0, 1.3),
            position_us: (self.pos_secs * 1_000_000.0).max(0.0) as i64,
            can_go_next: has_queue || has_track,
            can_go_previous: has_queue || has_track,
            can_play: has_track,
            can_pause: has_track,
            can_seek: has_track && self.duration_secs > 0.0,
            track_id,
            title,
            artist,
            album,
            art_url,
            duration_us: (self.duration_secs * 1_000_000.0).max(0.0) as i64,
        }
    }

    pub async fn handle_mpris_cmd(&mut self, cmd: MprisCmd) {
        match cmd {
            MprisCmd::Play => {
                if self.current_track.is_some() {
                    self.paused = false;
                    self.player.set_pause(false).await;
                }
            }
            MprisCmd::Pause => {
                if self.current_track.is_some() {
                    self.paused = true;
                    self.player.set_pause(true).await;
                }
            }
            MprisCmd::PlayPause => {
                if self.current_track.is_some() {
                    self.paused = !self.paused;
                    self.player.set_pause(self.paused).await;
                }
            }
            MprisCmd::Stop => {
                self.paused = true;
                self.player.stop().await;
            }
            MprisCmd::Next => {
                self.play_next().await;
            }
            MprisCmd::Previous => {
                self.play_prev().await;
            }
            MprisCmd::SeekRelative(secs) => {
                self.player.seek_relative(secs).await;
            }
            MprisCmd::SetPosition(target_secs) => {
                let delta = target_secs - self.pos_secs;
                self.player.seek_relative(delta).await;
            }
            MprisCmd::SetVolume(vol) => {
                self.config.volume = (vol * 100.0).clamp(0.0, 130.0);
                self.player.set_volume(self.config.volume).await;
                let _ = self.config.save();
            }
            MprisCmd::SetShuffle(s) => {
                self.shuffle = s;
                self.status_msg = format!("Shuffle: {}", if self.shuffle { "On" } else { "Off" });
            }
            MprisCmd::SetLoopStatus(status) => {
                self.repeat = match status.as_str() {
                    "Track" => RepeatMode::One,
                    "Playlist" => RepeatMode::All,
                    _ => RepeatMode::Off,
                };
                self.status_msg = format!("Repeat: {}", self.repeat.label());
            }
            MprisCmd::Quit => {
                self.should_quit = true;
            }
        }
    }
}
