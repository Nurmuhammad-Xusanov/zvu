#[cfg(unix)]
use std::collections::HashMap;
#[cfg(unix)]
use std::sync::{Arc, RwLock};
use tokio::sync::mpsc;
#[cfg(unix)]
use zbus::connection::Builder;
#[cfg(unix)]
use zbus::fdo;
#[cfg(unix)]
use zbus::interface;
#[cfg(unix)]
use zbus::object_server::SignalEmitter;
#[cfg(unix)]
use zbus::zvariant::{ObjectPath, OwnedObjectPath, OwnedValue, Str, Value};
#[cfg(unix)]
use zbus::Connection;

#[cfg(unix)]
const OBJECT_PATH: &str = "/org/mpris/MediaPlayer2";
#[cfg(unix)]
const PLAYER_IFACE: &str = "org.mpris.MediaPlayer2.Player";

#[derive(Debug, Clone)]
pub enum MprisCmd {
    Play,
    Pause,
    PlayPause,
    Stop,
    Next,
    Previous,
    SeekRelative(f64),
    SetPosition(f64),
    SetVolume(f64),
    SetShuffle(bool),
    SetLoopStatus(String),
    Quit,
}

#[derive(Debug, Clone, PartialEq)]
pub struct MprisSnapshot {
    pub playback_status: &'static str,
    pub loop_status: &'static str,
    pub shuffle: bool,
    pub volume: f64,
    pub position_us: i64,
    pub can_go_next: bool,
    pub can_go_previous: bool,
    pub can_play: bool,
    pub can_pause: bool,
    pub can_seek: bool,
    pub track_id: Option<String>,
    pub title: String,
    pub artist: String,
    pub album: String,
    pub art_url: Option<String>,
    pub duration_us: i64,
}

impl Default for MprisSnapshot {
    fn default() -> Self {
        Self {
            playback_status: "Stopped",
            loop_status: "None",
            shuffle: false,
            volume: 1.0,
            position_us: 0,
            can_go_next: false,
            can_go_previous: false,
            can_play: false,
            can_pause: false,
            can_seek: false,
            track_id: None,
            title: String::new(),
            artist: String::new(),
            album: String::new(),
            art_url: None,
            duration_us: 0,
        }
    }
}

#[cfg(unix)]
impl MprisSnapshot {
    fn metadata_equal(&self, other: &Self) -> bool {
        self.track_id == other.track_id
            && self.title == other.title
            && self.artist == other.artist
            && self.album == other.album
            && self.art_url == other.art_url
            && self.duration_us == other.duration_us
    }
}

#[cfg(unix)]
struct MprisRoot {
    cmd_tx: mpsc::UnboundedSender<MprisCmd>,
}

#[cfg(unix)]
#[interface(name = "org.mpris.MediaPlayer2")]
impl MprisRoot {
    async fn raise(&self) {}

    async fn quit(&self) {
        let _ = self.cmd_tx.send(MprisCmd::Quit);
    }

    #[zbus(property)]
    async fn can_quit(&self) -> bool {
        true
    }

    #[zbus(property)]
    async fn can_raise(&self) -> bool {
        false
    }

    #[zbus(property)]
    async fn has_track_list(&self) -> bool {
        false
    }

    #[zbus(property)]
    async fn identity(&self) -> &'static str {
        "zvu"
    }

    #[zbus(property)]
    async fn desktop_entry(&self) -> &'static str {
        "zvu"
    }

    #[zbus(property)]
    async fn supported_uri_schemes(&self) -> Vec<String> {
        Vec::new()
    }

    #[zbus(property)]
    async fn supported_mime_types(&self) -> Vec<String> {
        Vec::new()
    }
}

#[cfg(unix)]
struct MprisPlayer {
    state: Arc<RwLock<MprisSnapshot>>,
    cmd_tx: mpsc::UnboundedSender<MprisCmd>,
}

#[cfg(unix)]
fn build_metadata(snap: &MprisSnapshot) -> HashMap<String, OwnedValue> {
    let mut map = HashMap::new();
    let Some(raw_id) = snap.track_id.as_deref() else {
        return map;
    };

    let safe_id: String = raw_id
        .chars()
        .map(|c| if c.is_ascii_alphanumeric() || c == '_' { c } else { '_' })
        .collect();
    let path_str = format!("/org/mpris/MediaPlayer2/Track/{safe_id}");
    if let Ok(path) = ObjectPath::try_from(path_str) {
        let owned = OwnedObjectPath::from(path);
        if let Ok(v) = OwnedValue::try_from(Value::from(owned)) {
            map.insert("mpris:trackid".to_string(), v);
        }
    }

    if snap.duration_us > 0 {
        if let Ok(v) = OwnedValue::try_from(Value::from(snap.duration_us)) {
            map.insert("mpris:length".to_string(), v);
        }
    }
    if !snap.title.is_empty() {
        if let Ok(v) = OwnedValue::try_from(Value::from(Str::from(snap.title.as_str()))) {
            map.insert("xesam:title".to_string(), v);
        }
    }
    if !snap.artist.is_empty() {
        let artists: Vec<String> = vec![snap.artist.clone()];
        if let Ok(v) = OwnedValue::try_from(Value::from(artists)) {
            map.insert("xesam:artist".to_string(), v);
        }
    }
    if !snap.album.is_empty() {
        if let Ok(v) = OwnedValue::try_from(Value::from(Str::from(snap.album.as_str()))) {
            map.insert("xesam:album".to_string(), v);
        }
    }
    if let Some(art) = &snap.art_url {
        if !art.is_empty() {
            if let Ok(v) = OwnedValue::try_from(Value::from(Str::from(art.as_str()))) {
                map.insert("mpris:artUrl".to_string(), v);
            }
        }
    }
    map
}

#[cfg(unix)]
#[interface(name = "org.mpris.MediaPlayer2.Player")]
impl MprisPlayer {
    async fn next(&self) {
        let _ = self.cmd_tx.send(MprisCmd::Next);
    }

    async fn previous(&self) {
        let _ = self.cmd_tx.send(MprisCmd::Previous);
    }

    async fn pause(&self) {
        let _ = self.cmd_tx.send(MprisCmd::Pause);
    }

    async fn play_pause(&self) {
        let _ = self.cmd_tx.send(MprisCmd::PlayPause);
    }

    async fn stop(&self) {
        let _ = self.cmd_tx.send(MprisCmd::Stop);
    }

    async fn play(&self) {
        let _ = self.cmd_tx.send(MprisCmd::Play);
    }

    async fn seek(&self, offset: i64) {
        let _ = self
            .cmd_tx
            .send(MprisCmd::SeekRelative(offset as f64 / 1_000_000.0));
    }

    async fn set_position(&self, _track_id: ObjectPath<'_>, position: i64) {
        let _ = self
            .cmd_tx
            .send(MprisCmd::SetPosition((position.max(0)) as f64 / 1_000_000.0));
    }

    async fn open_uri(&self, _uri: String) {}

    #[zbus(property)]
    async fn playback_status(&self) -> String {
        self.state
            .read()
            .map(|s| s.playback_status.to_string())
            .unwrap_or_else(|_| "Stopped".to_string())
    }

    #[zbus(property)]
    async fn loop_status(&self) -> String {
        self.state
            .read()
            .map(|s| s.loop_status.to_string())
            .unwrap_or_else(|_| "None".to_string())
    }

    #[zbus(property)]
    async fn set_loop_status(&self, status: String) -> fdo::Result<()> {
        let _ = self.cmd_tx.send(MprisCmd::SetLoopStatus(status));
        Ok(())
    }

    #[zbus(property)]
    async fn rate(&self) -> f64 {
        1.0
    }

    #[zbus(property)]
    async fn set_rate(&self, _rate: f64) -> fdo::Result<()> {
        Ok(())
    }

    #[zbus(property)]
    async fn shuffle(&self) -> bool {
        self.state.read().map(|s| s.shuffle).unwrap_or(false)
    }

    #[zbus(property)]
    async fn set_shuffle(&self, shuffle: bool) -> fdo::Result<()> {
        let _ = self.cmd_tx.send(MprisCmd::SetShuffle(shuffle));
        Ok(())
    }

    #[zbus(property)]
    async fn metadata(&self) -> HashMap<String, OwnedValue> {
        self.state
            .read()
            .map(|s| build_metadata(&s))
            .unwrap_or_default()
    }

    #[zbus(property)]
    async fn volume(&self) -> f64 {
        self.state.read().map(|s| s.volume).unwrap_or(1.0)
    }

    #[zbus(property)]
    async fn set_volume(&self, volume: f64) -> fdo::Result<()> {
        let _ = self
            .cmd_tx
            .send(MprisCmd::SetVolume(volume.clamp(0.0, 1.3)));
        Ok(())
    }

    #[zbus(property)]
    async fn position(&self) -> i64 {
        self.state.read().map(|s| s.position_us).unwrap_or(0)
    }

    #[zbus(property)]
    async fn minimum_rate(&self) -> f64 {
        1.0
    }

    #[zbus(property)]
    async fn maximum_rate(&self) -> f64 {
        1.0
    }

    #[zbus(property)]
    async fn can_go_next(&self) -> bool {
        self.state.read().map(|s| s.can_go_next).unwrap_or(false)
    }

    #[zbus(property)]
    async fn can_go_previous(&self) -> bool {
        self.state
            .read()
            .map(|s| s.can_go_previous)
            .unwrap_or(false)
    }

    #[zbus(property)]
    async fn can_play(&self) -> bool {
        self.state.read().map(|s| s.can_play).unwrap_or(false)
    }

    #[zbus(property)]
    async fn can_pause(&self) -> bool {
        self.state.read().map(|s| s.can_pause).unwrap_or(false)
    }

    #[zbus(property)]
    async fn can_seek(&self) -> bool {
        self.state.read().map(|s| s.can_seek).unwrap_or(false)
    }

    #[zbus(property)]
    async fn can_control(&self) -> bool {
        true
    }
}

#[cfg(unix)]
pub struct MprisServer {
    conn: Connection,
    state: Arc<RwLock<MprisSnapshot>>,
    last_emitted: MprisSnapshot,
}

#[cfg(unix)]
impl MprisServer {
    pub async fn start(cmd_tx: mpsc::UnboundedSender<MprisCmd>) -> Option<Self> {
        let state = Arc::new(RwLock::new(MprisSnapshot::default()));
        let base_name = "org.mpris.MediaPlayer2.zvu";
        let conn = {
            let root = MprisRoot {
                cmd_tx: cmd_tx.clone(),
            };
            let player = MprisPlayer {
                state: state.clone(),
                cmd_tx: cmd_tx.clone(),
            };
            match Builder::session()
                .ok()?
                .name(base_name)
                .ok()?
                .serve_at(OBJECT_PATH, root)
                .ok()?
                .serve_at(OBJECT_PATH, player)
                .ok()?
                .build()
                .await
            {
                Ok(c) => c,
                Err(_) => {
                    let pid_name = format!("{base_name}.instance{}", std::process::id());
                    let root = MprisRoot {
                        cmd_tx: cmd_tx.clone(),
                    };
                    let player = MprisPlayer {
                        state: state.clone(),
                        cmd_tx,
                    };
                    Builder::session()
                        .ok()?
                        .name(pid_name)
                        .ok()?
                        .serve_at(OBJECT_PATH, root)
                        .ok()?
                        .serve_at(OBJECT_PATH, player)
                        .ok()?
                        .build()
                        .await
                        .ok()?
                }
            }
        };

        Some(Self {
            conn,
            state,
            last_emitted: MprisSnapshot::default(),
        })
    }

    pub async fn update(&mut self, next: MprisSnapshot) {
        let prev = self.last_emitted.clone();
        if let Ok(mut guard) = self.state.write() {
            *guard = next.clone();
        }

        let changed = prev.playback_status != next.playback_status
            || prev.loop_status != next.loop_status
            || prev.shuffle != next.shuffle
            || (prev.volume - next.volume).abs() > 0.001
            || prev.can_go_next != next.can_go_next
            || prev.can_go_previous != next.can_go_previous
            || prev.can_play != next.can_play
            || prev.can_pause != next.can_pause
            || prev.can_seek != next.can_seek
            || !prev.metadata_equal(&next);

        if !changed {
            return;
        }

        self.last_emitted = next.clone();

        let Ok(emitter) = SignalEmitter::new(&self.conn, OBJECT_PATH) else {
            return;
        };
        let Ok(iface_name) = zbus::names::InterfaceName::try_from(PLAYER_IFACE) else {
            return;
        };

        let mut props: HashMap<&str, Value<'_>> = HashMap::new();
        if prev.playback_status != next.playback_status {
            props.insert("PlaybackStatus", Value::from(next.playback_status));
        }
        if prev.loop_status != next.loop_status {
            props.insert("LoopStatus", Value::from(next.loop_status));
        }
        if prev.shuffle != next.shuffle {
            props.insert("Shuffle", Value::from(next.shuffle));
        }
        if (prev.volume - next.volume).abs() > 0.001 {
            props.insert("Volume", Value::from(next.volume));
        }
        if prev.can_go_next != next.can_go_next {
            props.insert("CanGoNext", Value::from(next.can_go_next));
        }
        if prev.can_go_previous != next.can_go_previous {
            props.insert("CanGoPrevious", Value::from(next.can_go_previous));
        }
        if prev.can_play != next.can_play {
            props.insert("CanPlay", Value::from(next.can_play));
        }
        if prev.can_pause != next.can_pause {
            props.insert("CanPause", Value::from(next.can_pause));
        }
        if prev.can_seek != next.can_seek {
            props.insert("CanSeek", Value::from(next.can_seek));
        }

        let meta_owned;
        if !prev.metadata_equal(&next) {
            meta_owned = build_metadata(&next);
            props.insert("Metadata", Value::from(meta_owned));
        }

        if !props.is_empty() {
            let _ = fdo::Properties::properties_changed(
                &emitter,
                iface_name,
                props,
                std::borrow::Cow::Borrowed(&[]),
            )
            .await;
        }
    }
}

#[cfg(not(unix))]
pub struct MprisServer;

#[cfg(not(unix))]
impl MprisServer {
    pub async fn start(_cmd_tx: mpsc::UnboundedSender<MprisCmd>) -> Option<Self> {
        None
    }

    pub async fn update(&mut self, _next: MprisSnapshot) {}
}
