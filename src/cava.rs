use std::path::PathBuf;
use std::process::Stdio;
use tokio::io::{AsyncBufReadExt, BufReader};
use tokio::process::{Child, Command};
use tokio::sync::watch;

#[derive(Debug, Clone)]
pub struct CavaFrame {
    pub bars: Vec<u16>,
    pub peaks: Vec<u16>,
}

pub struct CavaStream {
    child: Option<Child>,
    config_path: PathBuf,
    pub rx: watch::Receiver<CavaFrame>,
}

impl CavaStream {
    pub fn start(bars: usize) -> Self {
        let pid = std::process::id();
        let config_path = std::env::temp_dir().join(format!("zvu-cava-{pid}.conf"));
        let raw_target = if cfg!(windows) {
            "stdout"
        } else {
            "/dev/stdout"
        };
        let config_content = format!(
            "[general]\nframerate = 60\nbars = {bars}\nautosens = 1\n\n[smoothing]\nintegral = 70\ngravity = 130\n\n[output]\nmethod = raw\nraw_target = {raw_target}\ndata_format = ascii\nascii_max_range = 100\nbar_delimiter = 59\n"
        );
        let _ = std::fs::write(&config_path, config_content);

        let init = CavaFrame {
            bars: vec![0_u16; bars],
            peaks: vec![0_u16; bars],
        };
        let (tx, rx) = watch::channel(init);

        let child = match Command::new("cava")
            .arg("-p")
            .arg(&config_path)
            .stdin(Stdio::null())
            .stdout(Stdio::piped())
            .stderr(Stdio::null())
            .spawn()
        {
            Ok(mut c) => {
                if let Some(stdout) = c.stdout.take() {
                    tokio::spawn(async move {
                        let mut lines = BufReader::new(stdout).lines();
                        let mut peaks = vec![0_u16; bars];
                        while let Ok(Some(line)) = lines.next_line().await {
                            let parsed: Vec<u16> = line
                                .split(';')
                                .filter(|s| !s.is_empty())
                                .filter_map(|s| s.trim().parse::<u16>().ok())
                                .collect();
                            if !parsed.is_empty() {
                                if peaks.len() != parsed.len() {
                                    peaks.resize(parsed.len(), 0);
                                }
                                for (p, &v) in peaks.iter_mut().zip(parsed.iter()) {
                                    if v >= *p {
                                        *p = v;
                                    } else {
                                        *p = p.saturating_sub(2);
                                    }
                                }
                                let _ = tx.send(CavaFrame {
                                    bars: parsed,
                                    peaks: peaks.clone(),
                                });
                            }
                        }
                    });
                }
                Some(c)
            }
            Err(_) => None,
        };

        Self {
            child,
            config_path,
            rx,
        }
    }
}

impl Drop for CavaStream {
    fn drop(&mut self) {
        if let Some(child) = &mut self.child {
            let _ = child.start_kill();
        }
        let _ = std::fs::remove_file(&self.config_path);
    }
}
