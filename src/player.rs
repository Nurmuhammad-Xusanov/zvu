use anyhow::{Context, Result};
use serde_json::{json, Value};
use std::path::PathBuf;
use std::process::Stdio;
use std::sync::Arc;
use tokio::io::{AsyncBufReadExt, AsyncWriteExt, BufReader};
use tokio::net::UnixStream;
use tokio::process::{Child, Command};
use tokio::sync::{mpsc, Mutex};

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

pub struct MpvPlayer {
    child: Child,
    socket_path: PathBuf,
    writer: Arc<Mutex<Option<tokio::net::unix::OwnedWriteHalf>>>,
}

impl MpvPlayer {
    pub async fn spawn(initial_volume: f64, event_tx: mpsc::UnboundedSender<PlayerEvent>) -> Result<Self> {
        let pid = std::process::id();
        let socket_path = PathBuf::from(format!("/tmp/zvu-mpv-{pid}.sock"));
        let _ = std::fs::remove_file(&socket_path);

        let mut cmd = Command::new("mpv");
        cmd.arg("--no-video")
            .arg("--really-quiet")
            .arg("--idle=yes")
            .arg("--audio-display=no")
            .arg(format!("--volume={initial_volume}"))
            .arg(format!("--input-ipc-server={}", socket_path.display()))
            .stdin(Stdio::null())
            .stdout(Stdio::null())
            .stderr(Stdio::null());

        let child = cmd.spawn().context("Failed to spawn mpv (is mpv installed?)")?;

        // Wait briefly for mpv to create the IPC socket
        let mut stream = None;
        for _ in 0..30 {
            if socket_path.exists() {
                if let Ok(s) = UnixStream::connect(&socket_path).await {
                    stream = Some(s);
                    break;
                }
            }
            tokio::time::sleep(std::time::Duration::from_millis(40)).await;
        }

        let stream = stream.context("Timed out waiting for mpv IPC socket")?;
        let (read_half, write_half) = stream.into_split();
        let writer = Arc::new(Mutex::new(Some(write_half)));

        // Observe playback properties for instant, zero-polling updates
        {
            let mut guard = writer.lock().await;
            if let Some(w) = guard.as_mut() {
                let init_cmds = concat!(
                    "{\"command\":[\"observe_property\",1,\"time-pos\"]}\n",
                    "{\"command\":[\"observe_property\",2,\"duration\"]}\n",
                    "{\"command\":[\"observe_property\",3,\"pause\"]}\n"
                );
                let _ = w.write_all(init_cmds.as_bytes()).await;
            }
        }

        // Background reader task for mpv events
        tokio::spawn(async move {
            let mut lines = BufReader::new(read_half).lines();
            let mut pos_secs = 0.0_f64;
            let mut duration_secs = 0.0_f64;
            let mut paused = false;

            while let Ok(Some(line)) = lines.next_line().await {
                let Ok(val) = serde_json::from_str::<Value>(&line) else {
                    continue;
                };
                if let Some(event) = val.get("event").and_then(|e| e.as_str()) {
                    match event {
                        "property-change" => {
                            let name = val.get("name").and_then(|n| n.as_str()).unwrap_or("");
                            match name {
                                "time-pos" => {
                                    if let Some(v) = val.get("data").and_then(|d| d.as_f64()) {
                                        pos_secs = v;
                                        let _ = event_tx.send(PlayerEvent::Progress {
                                            pos_secs,
                                            duration_secs,
                                            paused,
                                        });
                                    }
                                }
                                "duration" => {
                                    if let Some(v) = val.get("data").and_then(|d| d.as_f64()) {
                                        duration_secs = v;
                                        let _ = event_tx.send(PlayerEvent::Progress {
                                            pos_secs,
                                            duration_secs,
                                            paused,
                                        });
                                    }
                                }
                                "pause" => {
                                    if let Some(v) = val.get("data").and_then(|d| d.as_bool()) {
                                        paused = v;
                                        let _ = event_tx.send(PlayerEvent::Progress {
                                            pos_secs,
                                            duration_secs,
                                            paused,
                                        });
                                    }
                                }
                                _ => {}
                            }
                        }
                        "end-file" => {
                            let reason = val.get("reason").and_then(|r| r.as_str()).unwrap_or("");
                            if reason == "eof" {
                                let _ = event_tx.send(PlayerEvent::TrackEnded);
                            } else if reason == "error" {
                                let _ = event_tx.send(PlayerEvent::Error(
                                    "mpv playback error".to_string(),
                                ));
                            }
                        }
                        _ => {}
                    }
                }
            }
        });

        Ok(Self {
            child,
            socket_path,
            writer,
        })
    }

    async fn send_cmd(&self, cmd: Value) {
        let mut line = serde_json::to_string(&cmd).unwrap_or_default();
        line.push('\n');
        let mut guard = self.writer.lock().await;
        if let Some(w) = guard.as_mut() {
            let _ = w.write_all(line.as_bytes()).await;
        }
    }

    pub async fn play_url(&self, url: &str) {
        self.send_cmd(json!({ "command": ["loadfile", url, "replace"] }))
            .await;
        self.send_cmd(json!({ "command": ["set_property", "pause", false] }))
            .await;
    }

    pub async fn set_pause(&self, paused: bool) {
        self.send_cmd(json!({ "command": ["set_property", "pause", paused] }))
            .await;
    }

    pub async fn seek_relative(&self, secs: f64) {
        self.send_cmd(json!({ "command": ["seek", secs, "relative"] }))
            .await;
    }

    pub async fn set_volume(&self, volume: f64) {
        let clamped = volume.clamp(0.0, 130.0);
        self.send_cmd(json!({ "command": ["set_property", "volume", clamped] }))
            .await;
    }

    pub async fn stop(&self) {
        self.send_cmd(json!({ "command": ["stop"] })).await;
    }
}

impl Drop for MpvPlayer {
    fn drop(&mut self) {
        let _ = self.child.start_kill();
        let _ = std::fs::remove_file(&self.socket_path);
    }
}
