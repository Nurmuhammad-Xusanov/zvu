use anyhow::Result;
use rodio::{Decoder, OutputStream, Sink, Source};
use std::io::Cursor;
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::mpsc as std_mpsc;
use std::sync::Arc;
use std::time::Duration;
use tokio::sync::mpsc;

#[derive(Debug, Clone)]
pub enum PlayerEvent {
    Progress {
        pos_secs: f64,
        duration_secs: f64,
        paused: bool,
    },
    TrackEnded,
    Error(String),
}

enum PlayerCmd {
    LoadBytes { gen: u64, bytes: Vec<u8> },
    SetPause(bool),
    SeekRelative(f64),
    SetVolume(f64),
    Stop,
}

pub struct AudioPlayer {
    cmd_tx: std_mpsc::Sender<PlayerCmd>,
    http: reqwest::Client,
    generation: Arc<AtomicU64>,
}

impl AudioPlayer {
    pub async fn spawn(
        initial_volume: f64,
        event_tx: mpsc::UnboundedSender<PlayerEvent>,
    ) -> Result<Self> {
        let (cmd_tx, cmd_rx) = std_mpsc::channel::<PlayerCmd>();
        let generation = Arc::new(AtomicU64::new(0));
        let gen_thread = generation.clone();

        let http = reqwest::Client::builder()
            .timeout(Duration::from_secs(30))
            .build()?;

        std::thread::Builder::new()
            .name("zvu-audio".to_string())
            .spawn(move || {
                let Ok((_stream, stream_handle)) = OutputStream::try_default() else {
                    let _ = event_tx.send(PlayerEvent::Error(
                        "Failed to open audio output device".to_string(),
                    ));
                    return;
                };

                let mut sink: Option<Sink> = None;
                let mut volume = (initial_volume.clamp(0.0, 130.0) / 100.0) as f32;
                let mut paused = false;
                let mut track_duration_secs = 0.0_f64;
                let mut playing_track = false;

                loop {
                    match cmd_rx.recv_timeout(Duration::from_millis(180)) {
                        Ok(cmd) => match cmd {
                            PlayerCmd::LoadBytes { gen, bytes } => {
                                if gen != gen_thread.load(Ordering::SeqCst) {
                                    continue;
                                }
                                if let Some(old) = sink.take() {
                                    old.stop();
                                }
                                match Decoder::new(Cursor::new(bytes)) {
                                    Ok(source) => {
                                        track_duration_secs = source
                                            .total_duration()
                                            .map(|d| d.as_secs_f64())
                                            .unwrap_or(0.0);
                                        match Sink::try_new(&stream_handle) {
                                            Ok(new_sink) => {
                                                new_sink.set_volume(volume);
                                                new_sink.append(source);
                                                paused = false;
                                                playing_track = true;
                                                sink = Some(new_sink);
                                                let _ = event_tx.send(PlayerEvent::Progress {
                                                    pos_secs: 0.0,
                                                    duration_secs: track_duration_secs,
                                                    paused: false,
                                                });
                                            }
                                            Err(e) => {
                                                playing_track = false;
                                                let _ = event_tx.send(PlayerEvent::Error(format!(
                                                    "Audio sink error: {e}"
                                                )));
                                            }
                                        }
                                    }
                                    Err(e) => {
                                        playing_track = false;
                                        let _ = event_tx.send(PlayerEvent::Error(format!(
                                            "Decode error: {e}"
                                        )));
                                    }
                                }
                            }
                            PlayerCmd::SetPause(p) => {
                                paused = p;
                                if let Some(s) = &sink {
                                    if p {
                                        s.pause();
                                    } else {
                                        s.play();
                                    }
                                    let _ = event_tx.send(PlayerEvent::Progress {
                                        pos_secs: s.get_pos().as_secs_f64(),
                                        duration_secs: track_duration_secs,
                                        paused,
                                    });
                                }
                            }
                            PlayerCmd::SeekRelative(delta) => {
                                if let Some(s) = &sink {
                                    let cur = s.get_pos().as_secs_f64();
                                    let target = (cur + delta).max(0.0);
                                    let clamped = if track_duration_secs > 0.0 {
                                        target.min((track_duration_secs - 0.5).max(0.0))
                                    } else {
                                        target
                                    };
                                    let _ = s.try_seek(Duration::from_secs_f64(clamped));
                                    let _ = event_tx.send(PlayerEvent::Progress {
                                        pos_secs: s.get_pos().as_secs_f64(),
                                        duration_secs: track_duration_secs,
                                        paused,
                                    });
                                }
                            }
                            PlayerCmd::SetVolume(vol) => {
                                volume = (vol.clamp(0.0, 130.0) / 100.0) as f32;
                                if let Some(s) = &sink {
                                    s.set_volume(volume);
                                }
                            }
                            PlayerCmd::Stop => {
                                playing_track = false;
                                if let Some(old) = sink.take() {
                                    old.stop();
                                }
                            }
                        },
                        Err(std_mpsc::RecvTimeoutError::Timeout) => {}
                        Err(std_mpsc::RecvTimeoutError::Disconnected) => break,
                    }

                    if playing_track {
                        if let Some(s) = &sink {
                            if s.empty() {
                                playing_track = false;
                                sink = None;
                                let _ = event_tx.send(PlayerEvent::TrackEnded);
                            } else if !paused {
                                let _ = event_tx.send(PlayerEvent::Progress {
                                    pos_secs: s.get_pos().as_secs_f64(),
                                    duration_secs: track_duration_secs,
                                    paused,
                                });
                            }
                        }
                    }
                }
            })?;

        Ok(Self {
            cmd_tx,
            http,
            generation,
        })
    }

    pub async fn play_url(&self, url: &str) {
        let gen = self.generation.fetch_add(1, Ordering::SeqCst) + 1;
        let _ = self.cmd_tx.send(PlayerCmd::Stop);

        let http = self.http.clone();
        let url = url.to_string();
        let cmd_tx = self.cmd_tx.clone();
        let gen_ref = self.generation.clone();

        tokio::spawn(async move {
            if let Ok(resp) = http.get(&url).send().await {
                if let Ok(bytes) = resp.bytes().await {
                    if gen == gen_ref.load(Ordering::SeqCst) {
                        let _ = cmd_tx.send(PlayerCmd::LoadBytes {
                            gen,
                            bytes: bytes.to_vec(),
                        });
                    }
                }
            }
        });
    }

    pub async fn set_pause(&self, paused: bool) {
        let _ = self.cmd_tx.send(PlayerCmd::SetPause(paused));
    }

    pub async fn seek_relative(&self, secs: f64) {
        let _ = self.cmd_tx.send(PlayerCmd::SeekRelative(secs));
    }

    pub async fn set_volume(&self, volume: f64) {
        let _ = self.cmd_tx.send(PlayerCmd::SetVolume(volume));
    }

    pub async fn stop(&self) {
        self.generation.fetch_add(1, Ordering::SeqCst);
        let _ = self.cmd_tx.send(PlayerCmd::Stop);
    }
}
