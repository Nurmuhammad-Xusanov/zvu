use crate::app::{App, CavaStyle, InputMode, Tab};
use crate::theme::Palette;
use ratatui::layout::{Alignment, Constraint, Direction, Layout, Rect};
use ratatui::style::{Modifier, Style};
use ratatui::text::{Line, Span};
use ratatui::widgets::{Block, BorderType, Borders, Clear, List, ListItem, Paragraph, Wrap};
use ratatui::Frame;
use ratatui_image::StatefulImage;
use unicode_width::{UnicodeWidthChar, UnicodeWidthStr};

const BLOCKS: [char; 9] = [' ', '▁', '▂', '▃', '▄', '▅', '▆', '▇', '█'];
const SPINNER: [char; 4] = ['◐', '◓', '◑', '◒'];

pub fn draw(frame: &mut Frame, app: &mut App) {
    let pal = Palette::from_mode(app.config.theme);
    let area = frame.area();

    frame.render_widget(Block::default().style(pal.base()), area);

    let root = Layout::default()
        .direction(Direction::Vertical)
        .constraints([
            Constraint::Length(3), // Header & tabs
            Constraint::Min(10),   // Main split
            Constraint::Length(3), // Player bar
        ])
        .split(area);

    draw_header(frame, app, &pal, root[0]);
    draw_main(frame, app, &pal, root[1]);
    draw_player_bar(frame, app, &pal, root[2]);

    if app.input_mode == InputMode::TokenEntry {
        draw_token_modal(frame, app, &pal, area);
    } else if app.show_help {
        draw_help_modal(frame, app, &pal, area);
    }
}

fn draw_header(frame: &mut Frame, app: &App, pal: &Palette, area: Rect) {
    let block = Block::default()
        .borders(Borders::ALL)
        .border_type(BorderType::Rounded)
        .border_style(pal.border_style(false))
        .style(pal.panel());

    let inner = block.inner(area);
    frame.render_widget(block, area);

    let mut spans = vec![
        Span::styled(" ◈ zvu ", pal.accent_style()),
        Span::styled("│ ", pal.muted_style()),
    ];

    for tab in Tab::ALL {
        let active = tab == app.active_tab;
        if active {
            spans.push(Span::styled(
                format!(" {} ", tab.title()),
                pal.selection_style(),
            ));
        } else {
            spans.push(Span::styled(
                format!(" {} ", tab.title()),
                pal.muted_style(),
            ));
        }
        spans.push(Span::raw(" "));
    }

    let user_str = app
        .client
        .as_ref()
        .map(|c| format!("@{}", c.user_name))
        .unwrap_or_else(|| "offline".to_string());

    let live_dot = if app.current_track.is_some() && !app.paused {
        "● LIVE │ "
    } else {
        ""
    };

    let right_text = format!("{live_dot}{user_str} ");

    let header_chunks = Layout::default()
        .direction(Direction::Horizontal)
        .constraints([
            Constraint::Min(20),
            Constraint::Length(right_text.width() as u16 + 1),
        ])
        .split(inner);

    frame.render_widget(Paragraph::new(Line::from(spans)), header_chunks[0]);
    frame.render_widget(
        Paragraph::new(Span::styled(right_text, pal.muted_style())).alignment(Alignment::Right),
        header_chunks[1],
    );
}

fn draw_main(frame: &mut Frame, app: &mut App, pal: &Palette, area: Rect) {
    if app.lyrics_focus {
        draw_lyrics_focus_view(frame, app, pal, area);
        return;
    }

    let cols = Layout::default()
        .direction(Direction::Horizontal)
        .constraints([Constraint::Percentage(60), Constraint::Percentage(40)])
        .split(area);

    draw_left_panel(frame, app, pal, cols[0]);
    draw_right_panel(frame, app, pal, cols[1]);
}

fn draw_lyrics_focus_view(frame: &mut Frame, app: &mut App, pal: &Palette, area: Rect) {
    let chunks = Layout::default()
        .direction(Direction::Vertical)
        .constraints([
            Constraint::Length(9), // Cover + Track info
            Constraint::Min(8),    // Spacious centered Lyrics
            Constraint::Length(9), // Full-width Cava
        ])
        .split(area);

    // Top: Cover + Track Info
    let np_block = Block::default()
        .title(Span::styled(" ◉ Now Playing ", pal.accent_style()))
        .borders(Borders::ALL)
        .border_type(BorderType::Rounded)
        .border_style(pal.border_style(false))
        .style(pal.panel());
    let np_inner = np_block.inner(chunks[0]);
    frame.render_widget(np_block, chunks[0]);

    let np_split = Layout::default()
        .direction(Direction::Horizontal)
        .constraints([Constraint::Length(18), Constraint::Min(10)])
        .split(np_inner);
    draw_cover_art(frame, app, pal, np_split[0]);
    draw_track_meta(frame, app, pal, np_split[1]);

    // Middle: Spacious Yandex-style Lyrics
    let lyr_block = Block::default()
        .title(Span::styled(" ♪ Lyrics ", pal.accent_style()))
        .borders(Borders::ALL)
        .border_type(BorderType::Rounded)
        .border_style(pal.border_style(true))
        .style(pal.panel());
    let lyr_inner = lyr_block.inner(chunks[1]);
    frame.render_widget(lyr_block, chunks[1]);
    draw_lyrics_content(frame, app, pal, lyr_inner, true);

    // Bottom: Full-width Cava
    let cava_block = Block::default()
        .title(Span::styled(" ılıl Cava ", pal.accent_style()))
        .borders(Borders::ALL)
        .border_type(BorderType::Rounded)
        .border_style(pal.border_style(false))
        .style(pal.panel());
    let cava_inner = cava_block.inner(chunks[2]);
    frame.render_widget(cava_block, chunks[2]);
    draw_cava(frame, app, pal, cava_inner);
}

fn draw_left_panel(frame: &mut Frame, app: &mut App, pal: &Palette, area: Rect) {
    let title = match app.active_tab {
        Tab::MyWave => format!(" ◈ My Wave ({}) ", app.wave_tracks.len()),
        Tab::Liked => format!(" ♥ Liked ({}) ", app.liked_tracks.len()),
        Tab::Playlists => {
            if app.active_playlist_tracks.is_some() {
                format!(" ☰ {} ", app.active_playlist_title)
            } else {
                format!(" ☰ Playlists ({}) ", app.playlists.len())
            }
        }
        Tab::Search => " ⌕ Search ".to_string(),
        Tab::Queue => format!(" ≣ Queue ({}) ", app.queue.len()),
    };

    let show_input = app.input_mode == InputMode::Search
        || app.input_mode == InputMode::Filter
        || !app.filter_query.is_empty();

    let outer = Block::default()
        .title(Span::styled(title, pal.accent_style()))
        .borders(Borders::ALL)
        .border_type(BorderType::Rounded)
        .border_style(pal.border_style(true))
        .style(pal.panel());

    let inner = outer.inner(area);
    frame.render_widget(outer, area);

    let (header_area, list_area) = if show_input {
        let split = Layout::default()
            .direction(Direction::Vertical)
            .constraints([
                Constraint::Length(2),
                Constraint::Length(1),
                Constraint::Min(3),
            ])
            .split(inner);

        let prompt = match app.input_mode {
            InputMode::Search => format!(" ⌕ Search: {}_   (Esc or Tab to exit)", app.input_buffer),
            InputMode::Filter => format!(" ⌕ Filter: {}_   (Esc or Tab to exit)", app.input_buffer),
            _ => format!(" ⌕ Filter: {} (Esc to clear)", app.filter_query),
        };
        frame.render_widget(
            Paragraph::new(Span::styled(prompt, pal.accent_style())),
            split[0],
        );
        (Some(split[1]), split[2])
    } else {
        let split = Layout::default()
            .direction(Direction::Vertical)
            .constraints([Constraint::Length(1), Constraint::Min(3)])
            .split(inner);
        (Some(split[0]), split[1])
    };

    if app.active_tab == Tab::Playlists && app.active_playlist_tracks.is_none() {
        if let Some(h_area) = header_area {
            frame.render_widget(
                Paragraph::new(Span::styled("   #   Playlist", pal.muted_style())),
                h_area,
            );
        }
        let items: Vec<ListItem> = app
            .playlists
            .iter()
            .filter(|p| {
                app.filter_query.is_empty()
                    || p.title
                        .to_lowercase()
                        .contains(&app.filter_query.to_lowercase())
            })
            .enumerate()
            .map(|(i, p)| {
                let line = Line::from(vec![
                    Span::styled(format!("  {:>2}. ", i + 1), pal.muted_style()),
                    Span::styled(&p.title, Style::default().fg(pal.fg)),
                    Span::styled(format!("  ({} tracks)", p.track_count), pal.muted_style()),
                ]);
                ListItem::new(line)
            })
            .collect();

        let list = List::new(items).highlight_style(pal.selection_style());
        frame.render_stateful_widget(list, list_area, &mut app.list_state);
        return;
    }

    let current_id = app.current_track.as_ref().map(|t| t.id.as_str());
    let width = list_area.width as usize;

    // Column widths
    let fixed_cols = 17; // " ▶ 01. ♥ " (9) + " 03:45 " (8)
    let avail = width.saturating_sub(fixed_cols);
    let title_col = (avail * 58) / 100;
    let artist_col = avail.saturating_sub(title_col + 2);

    if let Some(h_area) = header_area {
        let hdr = format!(
            "   #     {}  {}  Time ",
            pad_display("Title", title_col),
            pad_display("Artist", artist_col)
        );
        frame.render_widget(
            Paragraph::new(Span::styled(hdr, pal.muted_style().add_modifier(Modifier::UNDERLINED))),
            h_area,
        );
    }

    let items: Vec<ListItem> = app
        .visible_tracks()
        .into_iter()
        .enumerate()
        .map(|(i, t)| {
            let is_playing = current_id == Some(t.id.as_str());
            let prefix = if is_playing { " ▶ " } else { "   " };
            let heart = if t.liked { "♥ " } else { "  " };
            let dur = fmt_time(t.duration_secs() as f64);

            let title_str = pad_display(&t.title, title_col);
            let artist_str = pad_display(&t.artists, artist_col);

            let title_style = if is_playing {
                pal.accent_style()
            } else {
                Style::default().fg(pal.fg)
            };

            let line = Line::from(vec![
                Span::styled(
                    format!("{prefix}{:>2}. ", i + 1),
                    if is_playing {
                        pal.accent_style()
                    } else {
                        pal.muted_style()
                    },
                ),
                Span::styled(heart, pal.muted_style()),
                Span::styled(title_str, title_style),
                Span::styled("  ", pal.muted_style()),
                Span::styled(artist_str, pal.muted_style()),
                Span::styled(format!(" {dur} "), pal.muted_style()),
            ]);
            ListItem::new(line)
        })
        .collect();

    if items.is_empty() {
        let empty_msg = match app.active_tab {
            Tab::MyWave => "Loading My Wave...",
            Tab::Search => "Press / to search Yandex Music",
            Tab::Queue => "Queue is empty. Press Enter on any track!",
            _ => "No tracks found",
        };
        frame.render_widget(
            Paragraph::new(Span::styled(empty_msg, pal.muted_style()))
                .alignment(Alignment::Center),
            list_area,
        );
    } else {
        let list = List::new(items).highlight_style(pal.selection_style());
        frame.render_stateful_widget(list, list_area, &mut app.list_state);
    }
}

fn draw_right_panel(frame: &mut Frame, app: &mut App, pal: &Palette, area: Rect) {
    let chunks = Layout::default()
        .direction(Direction::Vertical)
        .constraints([
            Constraint::Length(9),  // Now Playing + Cover Art (16x7)
            Constraint::Min(6),     // Synced Lyrics
            Constraint::Length(11), // Cava Visualizer
        ])
        .split(area);

    // 1. Now Playing with Album Cover Art (or animated Vinyl fallback)
    let np_block = Block::default()
        .title(Span::styled(" ◉ Now Playing ", pal.accent_style()))
        .borders(Borders::ALL)
        .border_type(BorderType::Rounded)
        .border_style(pal.border_style(false))
        .style(pal.panel());
    let np_inner = np_block.inner(chunks[0]);
    frame.render_widget(np_block, chunks[0]);

    let np_split = Layout::default()
        .direction(Direction::Horizontal)
        .constraints([Constraint::Length(18), Constraint::Min(10)])
        .split(np_inner);

    draw_cover_art(frame, app, pal, np_split[0]);
    draw_track_meta(frame, app, pal, np_split[1]);

    // 2. Synced Lyrics
    let lyr_block = Block::default()
        .title(Span::styled(" ♪ Lyrics ", pal.accent_style()))
        .borders(Borders::ALL)
        .border_type(BorderType::Rounded)
        .border_style(pal.border_style(false))
        .style(pal.panel());
    let lyr_inner = lyr_block.inner(chunks[1]);
    frame.render_widget(lyr_block, chunks[1]);
    draw_lyrics_content(frame, app, pal, lyr_inner, false);

    // 3. Cava Visualizer
    let cava_block = Block::default()
        .title(Span::styled(" ılıl Cava ", pal.accent_style()))
        .borders(Borders::ALL)
        .border_type(BorderType::Rounded)
        .border_style(pal.border_style(false))
        .style(pal.panel());
    let cava_inner = cava_block.inner(chunks[2]);
    frame.render_widget(cava_block, chunks[2]);

    draw_cava(frame, app, pal, cava_inner);
}

fn draw_cover_art(frame: &mut Frame, app: &mut App, pal: &Palette, area: Rect) {
    if let Some(protocol) = &mut app.current_cover {
        let img_widget = StatefulImage::default();
        frame.render_stateful_widget(img_widget, area, protocol);
    } else {
        let disc_char = if app.current_track.is_some() && !app.paused {
            SPINNER[app.spinner_tick % SPINNER.len()]
        } else {
            '◎'
        };

        let vinyl = vec![
            Line::from(""),
            Line::from(Span::styled("   ╭───────╮   ", pal.muted_style())),
            Line::from(Span::styled("   │ ╭───╮ │   ", pal.muted_style())),
            Line::from(vec![
                Span::styled("   │ │ ", pal.muted_style()),
                Span::styled(format!("{disc_char}"), pal.accent_style()),
                Span::styled(" │ │   ", pal.muted_style()),
            ]),
            Line::from(Span::styled("   │ ╰───╯ │   ", pal.muted_style())),
            Line::from(Span::styled("   ╰───────╯   ", pal.muted_style())),
        ];
        frame.render_widget(Paragraph::new(vinyl), area);
    }
}

fn draw_track_meta(frame: &mut Frame, app: &App, pal: &Palette, area: Rect) {
    if let Some(track) = &app.current_track {
        let heart = if track.liked { "♥ Liked" } else { "♡" };
        let state = if app.paused { "⏸ Paused" } else { "▶ Playing" };
        let w = area.width as usize;
        let lines = vec![
            Line::from(Span::styled(
                truncate_display(&track.title, w),
                pal.accent_style(),
            )),
            Line::from(Span::styled(
                truncate_display(&track.artists, w),
                Style::default().fg(pal.fg),
            )),
            Line::from(Span::styled(
                truncate_display(&track.album, w),
                pal.muted_style(),
            )),
            Line::from(""),
            Line::from(vec![
                Span::styled(state, pal.accent_style()),
                Span::styled("  •  ", pal.muted_style()),
                Span::styled(heart, pal.muted_style()),
                if !app.current_quality.is_empty() {
                    Span::styled(format!("  •  {}", app.current_quality), pal.muted_style())
                } else {
                    Span::raw("")
                },
            ]),
        ];
        frame.render_widget(Paragraph::new(lines), area);
    } else {
        frame.render_widget(
            Paragraph::new(vec![
                Line::from(""),
                Line::from(Span::styled("Nothing playing", pal.muted_style())),
                Line::from(Span::styled("Select a track & press Enter", pal.muted_style())),
            ]),
            area,
        );
    }
}

fn draw_lyrics_content(
    frame: &mut Frame,
    app: &App,
    pal: &Palette,
    area: Rect,
    spacious: bool,
) {
    if app.lyrics.is_empty() {
        frame.render_widget(
            Paragraph::new(vec![
                Line::from(""),
                Line::from(Span::styled("No lyrics available", pal.muted_style())),
            ])
            .alignment(Alignment::Center),
            area,
        );
        return;
    }

    let pos_ms = (app.pos_secs * 1000.0) as u64;
    let has_sync = app.lyrics.iter().any(|l| l.time_ms.is_some());
    let active_idx = if has_sync {
        app.lyrics
            .iter()
            .rposition(|l| l.time_ms.is_some_and(|t| t <= pos_ms))
            .unwrap_or(0)
    } else if app.duration_secs > 0.0 {
        let ratio = (app.pos_secs / app.duration_secs).clamp(0.0, 1.0);
        ((app.lyrics.len().saturating_sub(1)) as f64 * ratio).round() as usize
    } else {
        0
    };

    let height = area.height as usize;
    let lines_window = if spacious {
        (height / 2).max(3)
    } else {
        height.saturating_sub(2).max(3)
    };
    let half = lines_window / 2;
    let start = active_idx.saturating_sub(half);
    let end = (start + lines_window).min(app.lyrics.len());

    let mut lyr_lines: Vec<Line> = Vec::with_capacity(height);
    for (offset, l) in app.lyrics[start..end].iter().enumerate() {
        let idx = start + offset;
        let is_active = idx == active_idx;
        let dist = idx.abs_diff(active_idx);

        if is_active {
            lyr_lines.push(Line::from(""));
            lyr_lines.push(Line::from(Span::styled(
                format!(" ▸ {} ◂ ", l.text),
                pal.selection_style(),
            )));
            lyr_lines.push(Line::from(""));
        } else {
            let style = if dist <= 1 {
                Style::default().fg(pal.fg)
            } else {
                pal.muted_style()
            };
            lyr_lines.push(Line::from(Span::styled(l.text.as_str(), style)));
            if spacious {
                lyr_lines.push(Line::from(""));
            }
        }
    }

    frame.render_widget(
        Paragraph::new(lyr_lines)
            .alignment(Alignment::Center)
            .wrap(Wrap { trim: true }),
        area,
    );
}

fn draw_cava(frame: &mut Frame, app: &App, pal: &Palette, area: Rect) {
    if area.width == 0 || area.height == 0 {
        return;
    }
    let cava_frame = app.cava.rx.borrow();
    if cava_frame.bars.is_empty() {
        return;
    }

    let w = area.width as usize;
    let h = area.height as usize;

    match app.cava_style {
        CavaStyle::BarsPeaks => {
            // Spaced sleek vertical bars (bar + 1-char gap) with floating peak caps
            let max_units = h * 8;
            let mut rows: Vec<Line> = Vec::with_capacity(h);

            for row_idx in 0..h {
                let row_from_bottom = h - 1 - row_idx;
                let row_min = row_from_bottom * 8;
                let mut spans: Vec<Span> = Vec::with_capacity(w);

                for col in 0..w {
                    if col % 2 == 1 {
                        spans.push(Span::raw(" "));
                        continue;
                    }
                    let bar_idx = (col * cava_frame.bars.len()) / w;
                    let val = cava_frame.bars.get(bar_idx).copied().unwrap_or(0).min(100) as usize;
                    let peak = cava_frame.peaks.get(bar_idx).copied().unwrap_or(0).min(100) as usize;

                    let scaled = (val * max_units) / 100;
                    let peak_row = ((peak * h) / 100).min(h.saturating_sub(1));

                    let cell_units = scaled.saturating_sub(row_min).min(8);
                    if cell_units > 0 {
                        spans.push(Span::styled(
                            BLOCKS[cell_units].to_string(),
                            Style::default().fg(pal.bar_fill),
                        ));
                    } else if peak > 4 && row_from_bottom == peak_row {
                        spans.push(Span::styled("▪", pal.muted_style()));
                    } else {
                        spans.push(Span::raw(" "));
                    }
                }
                rows.push(Line::from(spans));
            }
            frame.render_widget(Paragraph::new(rows), area);
        }
        CavaStyle::MirroredWave => {
            // Symmetric waveform expanding up & down from the center
            let half_h = (h / 2).max(1);
            let max_units = half_h * 8;
            let mut rows: Vec<Line> = Vec::with_capacity(h);

            for row_idx in 0..h {
                let mut line_str = String::with_capacity(w);
                let dist_from_center = if row_idx < half_h {
                    half_h - 1 - row_idx
                } else {
                    row_idx - half_h
                };
                let row_min = dist_from_center * 8;

                for col in 0..w {
                    if col % 2 == 1 {
                        line_str.push(' ');
                        continue;
                    }
                    let bar_idx = (col * cava_frame.bars.len()) / w;
                    let val = cava_frame.bars.get(bar_idx).copied().unwrap_or(0).min(100) as usize;
                    let scaled = (val * max_units) / 100;
                    let cell_units = scaled.saturating_sub(row_min).min(8);
                    if cell_units == 0 && dist_from_center == 0 {
                        line_str.push('─');
                    } else if row_idx < half_h {
                        line_str.push(BLOCKS[cell_units]);
                    } else {
                        // Lower mirror
                        line_str.push(if cell_units > 0 { '▀' } else { ' ' });
                    }
                }
                rows.push(Line::from(Span::styled(
                    line_str,
                    Style::default().fg(pal.bar_fill),
                )));
            }
            frame.render_widget(Paragraph::new(rows), area);
        }
        CavaStyle::Blocks => {
            let max_units = h * 8;
            let mut rows: Vec<Line> = Vec::with_capacity(h);
            for row_idx in 0..h {
                let row_from_bottom = h - 1 - row_idx;
                let row_min = row_from_bottom * 8;
                let mut line_str = String::with_capacity(w);

                for col in 0..w {
                    let bar_idx = (col * cava_frame.bars.len()) / w;
                    let val = cava_frame.bars.get(bar_idx).copied().unwrap_or(0).min(100) as usize;
                    let scaled = (val * max_units) / 100;
                    let cell_units = scaled.saturating_sub(row_min).min(8);
                    line_str.push(BLOCKS[cell_units]);
                }

                rows.push(Line::from(Span::styled(
                    line_str,
                    Style::default().fg(pal.bar_fill),
                )));
            }
            frame.render_widget(Paragraph::new(rows), area);
        }
    }
}

fn draw_player_bar(frame: &mut Frame, app: &mut App, pal: &Palette, area: Rect) {
    let block = Block::default()
        .borders(Borders::ALL)
        .border_type(BorderType::Rounded)
        .border_style(pal.border_style(false))
        .style(pal.panel());
    let inner = block.inner(area);
    frame.render_widget(block, area);

    let icon = if app.current_track.is_some() && !app.paused {
        "⏸"
    } else {
        "▶"
    };
    let show_time = inner.width >= 52;
    let controls_str = format!(" ⏮ {icon} ⏭ ");
    let time_part = if show_time {
        format!(
            " {} / {} ",
            fmt_time(app.pos_secs),
            fmt_time(app.duration_secs)
        )
    } else {
        String::new()
    };
    let left_str = format!("{controls_str}{time_part}");

    // Responsive right-side info
    let vol_pct = app.config.volume.clamp(0.0, 100.0);
    let vol_blocks = ((vol_pct / 100.0) * 6.0).round() as usize;
    let vol_meter = format!(
        "{}{}",
        "█".repeat(vol_blocks),
        "░".repeat(6_usize.saturating_sub(vol_blocks))
    );
    let shuf = if app.shuffle { "Shuf" } else { "----" };
    let rep = app.repeat.label();
    let right_info = if inner.width >= 72 {
        format!(
            " {vol_meter} {:>3}% │ {shuf} │ {rep} ",
            app.config.volume as u16
        )
    } else if inner.width >= 44 {
        format!(" {:>3}% │ {rep} ", app.config.volume as u16)
    } else {
        String::new()
    };

    let left_w = (left_str.width() as u16).min(inner.width);
    let right_w = (right_info.width() as u16).min(inner.width.saturating_sub(left_w));

    let chunks = Layout::default()
        .direction(Direction::Horizontal)
        .constraints([
            Constraint::Length(left_w),
            Constraint::Min(0),
            Constraint::Length(right_w),
        ])
        .split(inner);

    // Record clickable hit-boxes for prev / play-pause / next / seek bar
    let y = chunks[0].y;
    let x0 = chunks[0].x;
    let prev_w = ("⏮".width() as u16).max(1);
    let icon_w = (icon.width() as u16).max(1);
    let next_w = ("⏭".width() as u16).max(1);
    let prev_x = x0.saturating_add(1);
    let play_x = prev_x.saturating_add(prev_w).saturating_add(1);
    let next_x = play_x.saturating_add(icon_w).saturating_add(1);
    app.player_rects.prev = Rect::new(prev_x, y, prev_w, 1);
    app.player_rects.play = Rect::new(play_x, y, icon_w, 1);
    app.player_rects.next = Rect::new(next_x, y, next_w, 1);
    app.player_rects.seek = chunks[1];

    frame.render_widget(
        Paragraph::new(Span::styled(left_str, pal.accent_style())),
        chunks[0],
    );

    let bar_w = chunks[1].width as usize;
    if bar_w > 0 {
        let ratio = if app.duration_secs > 0.0 {
            (app.pos_secs / app.duration_secs).clamp(0.0, 1.0)
        } else {
            0.0
        };
        let filled = ((bar_w.saturating_sub(1) as f64) * ratio).round() as usize;
        let empty = bar_w.saturating_sub(filled.saturating_add(1));
        let bar_line = Line::from(vec![
            Span::styled("━".repeat(filled), Style::default().fg(pal.bar_fill)),
            Span::styled("●", pal.accent_style()),
            Span::styled("─".repeat(empty), Style::default().fg(pal.bar_empty)),
        ]);
        frame.render_widget(Paragraph::new(bar_line), chunks[1]);
    }

    if right_w > 0 {
        frame.render_widget(
            Paragraph::new(Span::styled(right_info, pal.muted_style())).alignment(Alignment::Right),
            chunks[2],
        );
    }
}

fn draw_help_modal(frame: &mut Frame, app: &App, pal: &Palette, area: Rect) {
    let w = area.width.min(64);
    let h = area.height.min(20);
    let popup = Rect::new(
        area.x + (area.width.saturating_sub(w)) / 2,
        area.y + (area.height.saturating_sub(h)) / 2,
        w,
        h,
    );

    frame.render_widget(Clear, popup);
    let block = Block::default()
        .title(Span::styled(" ◈ Controls & Settings [h / Esc: close] ", pal.accent_style()))
        .borders(Borders::ALL)
        .border_type(BorderType::Rounded)
        .border_style(pal.border_style(true))
        .style(pal.panel());

    let inner = block.inner(popup);
    frame.render_widget(block, popup);

    let row = |k: &str, desc: &str| {
        Line::from(vec![
            Span::styled(format!("  {:<14}", k), pal.accent_style()),
            Span::styled(desc.to_string(), Style::default().fg(pal.fg)),
        ])
    };

    let lines = vec![
        Line::from(Span::styled(
            format!(
                "  Theme: {}  │  Quality: {}  │  Cava: {}",
                app.config.theme.label(),
                app.config.quality.label(),
                app.cava_style.label()
            ),
            pal.muted_style(),
        )),
        Line::from(Span::styled(format!("  Status: {}", app.status_msg), pal.muted_style())),
        Line::from(""),
        row("1 - 5 / Tab", "Switch tabs (Wave, Liked, Playlists, Search, Queue)"),
        row("j / k / ↑ / ↓", "Navigate list (g/G top/bottom, Enter to play)"),
        row("Space", "Play / Pause"),
        row("n / p", "Next / Previous track"),
        row("← / → (l)", "Seek -5s / +5s"),
        row("+ / -", "Volume up / down"),
        row("S / x", "Shuffle Play current list (Liked / Playlist)"),
        row("s / r", "Toggle Shuffle / Cycle Repeat"),
        row("f", "Like / Unlike playing track"),
        row("d", "Save playing/selected track to ~/Music/zvu"),
        row("a", "Add selected track to Queue"),
        row("/", "Search or Filter current list"),
        row("z / L", "Toggle Lyrics Focus mode"),
        row("v", "Cycle Cava visualizer style (Peaks/Mirror/Blocks)"),
        row("Q", "Cycle Audio Quality (320k / 192k / 128k)"),
        row("t", "Cycle Theme (Adaptive / Vantablack / White)"),
        row("w", "Refresh My Wave"),
        row("q", "Quit"),
    ];

    frame.render_widget(Paragraph::new(lines).wrap(Wrap { trim: true }), inner);
}

fn draw_token_modal(frame: &mut Frame, app: &App, pal: &Palette, area: Rect) {
    let w = area.width.min(68);
    let h = 11;
    let popup = Rect::new(
        area.x + (area.width.saturating_sub(w)) / 2,
        area.y + (area.height.saturating_sub(h)) / 2,
        w,
        h,
    );

    frame.render_widget(Clear, popup);
    let block = Block::default()
        .title(Span::styled(" Yandex Music OAuth Token ", pal.accent_style()))
        .borders(Borders::ALL)
        .border_type(BorderType::Rounded)
        .border_style(pal.border_style(true))
        .style(pal.panel());

    let inner = block.inner(popup);
    frame.render_widget(block, popup);

    let masked: String = "*".repeat(app.input_buffer.len().min(48));
    let lines = vec![
        Line::from(Span::styled(
            "Paste your Yandex Music OAuth token and press Enter:",
            Style::default().fg(pal.fg),
        )),
        Line::from(Span::styled(
            "(Saved to ~/.config/zvu/config.toml)",
            pal.muted_style(),
        )),
        Line::from(""),
        Line::from(Span::styled(format!(" > {masked}_"), pal.accent_style())),
        Line::from(""),
        Line::from(Span::styled(
            format!(" Status: {}", app.status_msg),
            pal.muted_style(),
        )),
        Line::from(Span::styled(
            " Tip: Or set YANDEX_MUSIC_TOKEN env var before launching.",
            pal.muted_style(),
        )),
    ];

    frame.render_widget(Paragraph::new(lines).wrap(Wrap { trim: true }), inner);
}

fn fmt_time(secs: f64) -> String {
    let total = secs.max(0.0) as u64;
    format!("{:02}:{:02}", total / 60, total % 60)
}

fn truncate_display(s: &str, max_width: usize) -> String {
    if max_width == 0 {
        return String::new();
    }
    if s.width() <= max_width {
        return s.to_string();
    }
    let mut out = String::new();
    let mut cur_w = 0;
    for ch in s.chars() {
        let cw = ch.width().unwrap_or(0);
        if cur_w + cw + 1 > max_width {
            out.push('…');
            break;
        }
        out.push(ch);
        cur_w += cw;
    }
    out
}

fn pad_display(s: &str, target_width: usize) -> String {
    let truncated = truncate_display(s, target_width);
    let w = truncated.width();
    if w < target_width {
        format!("{truncated}{}", " ".repeat(target_width - w))
    } else {
        truncated
    }
}
