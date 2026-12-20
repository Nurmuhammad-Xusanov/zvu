use crate::config::AudioQuality;
use anyhow::{anyhow, Context, Result};
use base64::{engine::general_purpose::STANDARD as BASE64, Engine as _};
use hmac::{Hmac, Mac};
use image::DynamicImage;
use md5::{Digest, Md5};
use reqwest::header::{HeaderMap, HeaderValue, AUTHORIZATION};
use serde::Deserialize;
use serde_json::Value;
use sha2::Sha256;
use std::time::{SystemTime, UNIX_EPOCH};

const API_BASE: &str = "https://api.music.yandex.net";
const CLIENT_HEADER: &str = "YandexMusicAndroid/24023621";
const LYRICS_SECRET: &[u8] = b"p93jhgh689SBReK6ghtw62qc";
const MP3_SIGN_SALT: &str = "XGRlBW9FXlekgbPrRHuSiA";

#[derive(Debug, Clone)]
pub struct Track {
    pub id: String,
    pub title: String,
    pub artists: String,
    pub album: String,
    pub duration_ms: u64,
    pub liked: bool,
    pub cover_url: Option<String>,
}

impl Track {
    pub fn duration_secs(&self) -> u64 {
        self.duration_ms / 1000
    }
}

#[derive(Debug, Clone)]
pub struct Playlist {
    pub kind: u64,
    pub owner_uid: u64,
    pub title: String,
    pub track_count: u64,
}

#[derive(Debug, Clone)]
pub struct LyricLine {
    pub time_ms: Option<u64>,
    pub text: String,
}

#[derive(Debug, Clone)]
pub struct WaveBatch {
    pub batch_id: String,
    pub tracks: Vec<Track>,
}

#[derive(Clone)]
pub struct YandexClient {
    http: reqwest::Client,
    pub uid: u64,
    pub user_name: String,
}

impl YandexClient {
    pub async fn connect(token: &str) -> Result<Self> {
        let mut headers = HeaderMap::new();
        let auth_val = HeaderValue::from_str(&format!("OAuth {}", token.trim()))
            .context("Invalid token format")?;
        headers.insert(AUTHORIZATION, auth_val);
        headers.insert(
            "X-Yandex-Music-Client",
            HeaderValue::from_static(CLIENT_HEADER),
        );

        let http = reqwest::Client::builder()
            .default_headers(headers)
            .timeout(std::time::Duration::from_secs(15))
            .build()?;

        let resp: ApiResponse<AccountStatusResult> = http
            .get(format!("{API_BASE}/account/status"))
            .send()
            .await
            .context("Failed to reach Yandex Music API")?
            .error_for_status()
            .context("Yandex Music rejected the token (401/403)")?
            .json()
            .await?;

        let uid = resp.result.account.uid;
        let user_name = resp
            .result
            .account
            .display_name
            .or(resp.result.account.login)
            .unwrap_or_else(|| format!("uid:{uid}"));

        Ok(Self {
            http,
            uid,
            user_name,
        })
    }

    pub async fn get_my_wave(&self, queue_track_id: Option<&str>) -> Result<WaveBatch> {
        let mut url = format!("{API_BASE}/rotor/station/user:onyourwave/tracks?settings2=true");
        if let Some(qid) = queue_track_id {
            url.push_str(&format!("&queue={qid}"));
        }

        let resp: ApiResponse<RotorTracksResult> = self
            .http
            .get(url)
            .send()
            .await?
            .error_for_status()?
            .json()
            .await?;

        let tracks = resp
            .result
            .sequence
            .into_iter()
            .filter_map(|item| item.track.map(parse_track))
            .collect();

        Ok(WaveBatch {
            batch_id: resp.result.batch_id.unwrap_or_default(),
            tracks,
        })
    }

    pub async fn send_rotor_feedback(
        &self,
        batch_id: &str,
        event_type: &str,
        track_id: &str,
        total_played_secs: f64,
    ) {
        if batch_id.is_empty() {
            return;
        }
        let now_secs = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .unwrap_or_default()
            .as_secs();
        let url = format!(
            "{API_BASE}/rotor/station/user:onyourwave/feedback?batch-id={batch_id}"
        );
        let body = serde_json::json!({
            "type": event_type,
            "timestamp": now_secs,
            "trackId": track_id,
            "totalPlayedSeconds": total_played_secs,
        });
        let _ = self.http.post(url).json(&body).send().await;
    }

    pub async fn get_liked_tracks(&self) -> Result<Vec<Track>> {
        let url = format!("{API_BASE}/users/{}/likes/tracks", self.uid);
        let resp: ApiResponse<LikesResult> = self
            .http
            .get(url)
            .send()
            .await?
            .error_for_status()?
            .json()
            .await?;

        let ids: Vec<String> = resp
            .result
            .library
            .tracks
            .into_iter()
            .take(250)
            .map(|t| t.id)
            .collect();

        if ids.is_empty() {
            return Ok(Vec::new());
        }

        let mut tracks = self.fetch_tracks_by_ids(&ids).await?;
        for t in &mut tracks {
            t.liked = true;
        }
        Ok(tracks)
    }

    async fn fetch_tracks_by_ids(&self, ids: &[String]) -> Result<Vec<Track>> {
        let mut all = Vec::with_capacity(ids.len());
        for chunk in ids.chunks(100) {
            let joined = chunk.join(",");
            let resp: ApiResponse<Vec<RawTrack>> = self
                .http
                .post(format!("{API_BASE}/tracks"))
                .form(&[("track-ids", joined.as_str())])
                .send()
                .await?
                .error_for_status()?
                .json()
                .await?;
            all.extend(resp.result.into_iter().map(parse_track));
        }
        Ok(all)
    }

    pub async fn get_playlists(&self) -> Result<Vec<Playlist>> {
        let url = format!("{API_BASE}/users/{}/playlists/list", self.uid);
        let resp: ApiResponse<Vec<RawPlaylist>> = self
            .http
            .get(url)
            .send()
            .await?
            .error_for_status()?
            .json()
            .await?;

        Ok(resp
            .result
            .into_iter()
            .map(|p| Playlist {
                kind: p.kind,
                owner_uid: p.owner.map(|o| o.uid).unwrap_or(self.uid),
                title: p.title,
                track_count: p.track_count.unwrap_or(0),
            })
            .collect())
    }

    pub async fn get_playlist_tracks(&self, owner_uid: u64, kind: u64) -> Result<Vec<Track>> {
        let url = format!("{API_BASE}/users/{owner_uid}/playlists/{kind}");
        let resp: ApiResponse<RawPlaylistDetail> = self
            .http
            .get(url)
            .send()
            .await?
            .error_for_status()?
            .json()
            .await?;

        let tracks = resp
            .result
            .tracks
            .unwrap_or_default()
            .into_iter()
            .filter_map(|item| item.track.map(parse_track))
            .collect();
        Ok(tracks)
    }

    pub async fn search(&self, query: &str) -> Result<Vec<Track>> {
        let resp: ApiResponse<SearchResult> = self
            .http
            .get(format!("{API_BASE}/search"))
            .query(&[("text", query), ("type", "track"), ("page", "0")])
            .send()
            .await?
            .error_for_status()?
            .json()
            .await?;

        let tracks = resp
            .result
            .tracks
            .map(|t| t.results.into_iter().map(parse_track).collect())
            .unwrap_or_default();
        Ok(tracks)
    }

    pub async fn like_track(&self, track_id: &str, like: bool) -> Result<()> {
        let action = if like { "add-multiple" } else { "remove" };
        let url = format!("{API_BASE}/users/{}/likes/tracks/{action}", self.uid);
        self.http
            .post(url)
            .form(&[("track-ids", track_id)])
            .send()
            .await?
            .error_for_status()?;
        Ok(())
    }

    pub async fn get_stream_url(
        &self,
        track_id: &str,
        quality: AudioQuality,
    ) -> Result<(String, String)> {
        let url = format!("{API_BASE}/tracks/{track_id}/download-info");
        let resp: ApiResponse<Vec<DownloadInfo>> = self
            .http
            .get(url)
            .send()
            .await?
            .error_for_status()?
            .json()
            .await?;

        let mut candidates = resp.result;
        if candidates.is_empty() {
            return Err(anyhow!("No download info available for track {track_id}"));
        }

        candidates.sort_by_key(|d| {
            let codec_bonus = if d.codec == "flac" {
                2000
            } else if d.codec == "mp3" {
                1000
            } else {
                0
            };
            codec_bonus + d.bitrate_in_kbps
        });

        let chosen = match quality {
            AudioQuality::High => candidates.pop().unwrap(),
            AudioQuality::Medium => {
                let pos = candidates
                    .iter()
                    .rposition(|d| d.bitrate_in_kbps <= 192)
                    .unwrap_or(candidates.len() / 2);
                candidates.swap_remove(pos)
            }
            AudioQuality::Low => candidates.swap_remove(0),
        };

        let quality_label = format!(
            "{} {}k",
            chosen.codec.to_uppercase(),
            chosen.bitrate_in_kbps
        );

        let xml = self
            .http
            .get(&chosen.download_info_url)
            .send()
            .await?
            .error_for_status()?
            .text()
            .await?;

        let host = extract_xml_tag(&xml, "host").ok_or_else(|| anyhow!("Missing host in XML"))?;
        let path = extract_xml_tag(&xml, "path").ok_or_else(|| anyhow!("Missing path in XML"))?;
        let ts = extract_xml_tag(&xml, "ts").ok_or_else(|| anyhow!("Missing ts in XML"))?;
        let s = extract_xml_tag(&xml, "s").ok_or_else(|| anyhow!("Missing s in XML"))?;

        let path_trimmed = path.strip_prefix('/').unwrap_or(&path);
        let sign_input = format!("{MP3_SIGN_SALT}{path_trimmed}{s}");
        let mut hasher = Md5::new();
        hasher.update(sign_input.as_bytes());
        let sign = format!("{:x}", hasher.finalize());

        Ok((
            format!("https://{host}/get-mp3/{sign}/{ts}{path}"),
            quality_label,
        ))
    }

    pub async fn get_lyrics(&self, track_id: &str, artist: &str, title: &str) -> Vec<LyricLine> {
        // 1. Try lrclib.net for accurate synced LRC lyrics (free, fast, no sign issues)
        let primary_artist = artist.split(',').next().unwrap_or(artist).trim();
        if let Ok(resp) = self
            .http
            .get("https://lrclib.net/api/get")
            .query(&[("artist_name", primary_artist), ("track_name", title)])
            .send()
            .await
        {
            if let Ok(json) = resp.json::<Value>().await {
                if let Some(synced) = json.get("syncedLyrics").and_then(|s| s.as_str()) {
                    let parsed = parse_lrc(synced);
                    if !parsed.is_empty() {
                        return parsed;
                    }
                }
            }
        }

        // 2. Try Yandex LRC endpoint
        let ts = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .unwrap_or_default()
            .as_secs();
        let msg = format!("{track_id}{ts}");
        if let Ok(mut mac) = Hmac::<Sha256>::new_from_slice(LYRICS_SECRET) {
            mac.update(msg.as_bytes());
            let sign = BASE64.encode(mac.finalize().into_bytes());
            if let Ok(resp) = self
                .http
                .get(format!("{API_BASE}/tracks/{track_id}/lyrics"))
                .query(&[
                    ("format", "LRC"),
                    ("timeStamp", &ts.to_string()),
                    ("sign", &sign),
                ])
                .send()
                .await
            {
                if let Ok(json) = resp.json::<Value>().await {
                    if let Some(dl_url) = json
                        .get("result")
                        .and_then(|r| r.get("downloadUrl"))
                        .and_then(|u| u.as_str())
                    {
                        if let Ok(lrc_resp) = self.http.get(dl_url).send().await {
                            if let Ok(lrc_text) = lrc_resp.text().await {
                                let parsed = parse_lrc(&lrc_text);
                                if !parsed.is_empty() {
                                    return parsed;
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Fallback to plain lyrics via supplement
        if let Ok(resp) = self
            .http
            .get(format!("{API_BASE}/tracks/{track_id}/supplement"))
            .send()
            .await
        {
            if let Ok(json) = resp.json::<Value>().await {
                if let Some(full) = json
                    .get("result")
                    .and_then(|r| r.get("lyrics"))
                    .and_then(|l| l.get("fullLyrics"))
                    .and_then(|t| t.as_str())
                {
                    return full
                        .lines()
                        .map(|line| LyricLine {
                            time_ms: None,
                            text: line.to_string(),
                        })
                        .collect();
                }
            }
        }

        Vec::new()
    }

    pub async fn fetch_cover_image(&self, url: &str) -> Option<DynamicImage> {
        let bytes = self.http.get(url).send().await.ok()?.bytes().await.ok()?;
        let img = image::load_from_memory(&bytes).ok()?;
        Some(round_image_corners(img, 24.0))
    }

    pub async fn download_bytes(&self, url: &str) -> Result<Vec<u8>> {
        let bytes = self
            .http
            .get(url)
            .send()
            .await?
            .error_for_status()?
            .bytes()
            .await?;
        Ok(bytes.to_vec())
    }
}

fn round_image_corners(img: DynamicImage, radius: f32) -> DynamicImage {
    let mut rgba = img.to_rgba8();
    let (w, h) = rgba.dimensions();
    let wf = w as f32;
    let hf = h as f32;
    let r = radius.min(wf / 2.0).min(hf / 2.0);

    for (x, y, pixel) in rgba.enumerate_pixels_mut() {
        let xf = x as f32;
        let yf = y as f32;
        let cx = if xf < r {
            Some(r)
        } else if xf >= wf - r {
            Some(wf - r - 1.0)
        } else {
            None
        };
        let cy = if yf < r {
            Some(r)
        } else if yf >= hf - r {
            Some(hf - r - 1.0)
        } else {
            None
        };

        if let (Some(cx), Some(cy)) = (cx, cy) {
            let dist = ((xf - cx).powi(2) + (yf - cy).powi(2)).sqrt();
            if dist > r + 0.5 {
                pixel[3] = 0;
            } else if dist > r - 0.5 {
                let coverage = (r + 0.5 - dist).clamp(0.0, 1.0);
                pixel[3] = (pixel[3] as f32 * coverage) as u8;
            }
        }
    }

    DynamicImage::ImageRgba8(rgba)
}

fn extract_xml_tag(xml: &str, tag: &str) -> Option<String> {
    let open = format!("<{tag}>");
    let close = format!("</{tag}>");
    let start = xml.find(&open)? + open.len();
    let end = xml[start..].find(&close)? + start;
    Some(xml[start..end].to_string())
}

fn parse_lrc(raw: &str) -> Vec<LyricLine> {
    let mut lines = Vec::new();
    for line in raw.lines() {
        let trimmed = line.trim();
        if let Some(rest) = trimmed.strip_prefix('[') {
            if let Some(bracket_end) = rest.find(']') {
                let ts_str = &rest[..bracket_end];
                let text = rest[bracket_end + 1..].trim().to_string();
                if let Some(time_ms) = parse_lrc_timestamp(ts_str) {
                    if !text.is_empty() {
                        lines.push(LyricLine {
                            time_ms: Some(time_ms),
                            text,
                        });
                    }
                    continue;
                }
            }
        }
    }
    lines
}

fn parse_lrc_timestamp(ts: &str) -> Option<u64> {
    let (mins, secs_part) = ts.split_once(':')?;
    let mins: u64 = mins.parse().ok()?;
    let (secs, frac) = if let Some((s, f)) = secs_part.split_once('.') {
        let s: u64 = s.parse().ok()?;
        let f_ms: u64 = match f.len() {
            1 => f.parse::<u64>().ok()? * 100,
            2 => f.parse::<u64>().ok()? * 10,
            3 => f.parse::<u64>().ok()?,
            _ => f[..3].parse::<u64>().ok()?,
        };
        (s, f_ms)
    } else {
        (secs_part.parse().ok()?, 0)
    };
    Some((mins * 60 + secs) * 1000 + frac)
}

fn parse_track(raw: RawTrack) -> Track {
    let artists = raw
        .artists
        .unwrap_or_default()
        .into_iter()
        .map(|a| a.name)
        .collect::<Vec<_>>()
        .join(", ");
    let album_obj = raw.albums.unwrap_or_default().into_iter().next();
    let raw_cover = raw
        .cover_uri
        .or_else(|| album_obj.as_ref().and_then(|a| a.cover_uri.clone()));
    let cover_url = raw_cover.map(|uri| {
        let clean = uri
            .trim_start_matches("https://")
            .trim_start_matches("http://")
            .replace("%%", "200x200");
        format!("https://{clean}")
    });
    let album = album_obj.map(|a| a.title).unwrap_or_default();

    let id = match &raw.id {
        Value::String(s) => s.clone(),
        Value::Number(n) => n.to_string(),
        other => other.to_string().trim_matches('"').to_string(),
    };

    Track {
        id,
        title: raw.title.unwrap_or_else(|| "Unknown".to_string()),
        artists: if artists.is_empty() {
            "Unknown Artist".to_string()
        } else {
            artists
        },
        album,
        duration_ms: raw.duration_ms.unwrap_or(0),
        liked: false,
        cover_url,
    }
}

#[derive(Deserialize)]
struct ApiResponse<T> {
    result: T,
}

#[derive(Deserialize)]
struct AccountStatusResult {
    account: AccountInfo,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct AccountInfo {
    uid: u64,
    login: Option<String>,
    display_name: Option<String>,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct RotorTracksResult {
    batch_id: Option<String>,
    sequence: Vec<RotorSequenceItem>,
}

#[derive(Deserialize)]
struct RotorSequenceItem {
    track: Option<RawTrack>,
}

#[derive(Deserialize)]
struct LikesResult {
    library: LikesLibrary,
}

#[derive(Deserialize)]
struct LikesLibrary {
    tracks: Vec<LikedTrackRef>,
}

#[derive(Deserialize)]
struct LikedTrackRef {
    id: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct RawTrack {
    id: Value,
    title: Option<String>,
    duration_ms: Option<u64>,
    artists: Option<Vec<RawArtist>>,
    albums: Option<Vec<RawAlbum>>,
    cover_uri: Option<String>,
}

#[derive(Deserialize)]
struct RawArtist {
    name: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct RawAlbum {
    title: String,
    cover_uri: Option<String>,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct RawPlaylist {
    kind: u64,
    title: String,
    track_count: Option<u64>,
    owner: Option<PlaylistOwner>,
}

#[derive(Deserialize)]
struct PlaylistOwner {
    uid: u64,
}

#[derive(Deserialize)]
struct RawPlaylistDetail {
    tracks: Option<Vec<PlaylistTrackItem>>,
}

#[derive(Deserialize)]
struct PlaylistTrackItem {
    track: Option<RawTrack>,
}

#[derive(Deserialize)]
struct SearchResult {
    tracks: Option<SearchTrackList>,
}

#[derive(Deserialize)]
struct SearchTrackList {
    results: Vec<RawTrack>,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct DownloadInfo {
    codec: String,
    bitrate_in_kbps: u32,
    download_info_url: String,
}
