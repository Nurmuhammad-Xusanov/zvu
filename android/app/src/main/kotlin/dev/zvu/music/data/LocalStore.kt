package dev.zvu.music.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Tiny private local store (SharedPreferences JSON, zero Room overhead, <1 MB RAM) for:
 * - Recently played History (capped at 60 entries)
 * - Private imported local audio tracks (visible only inside zvu, assignable to Liked / Playlists)
 * - Local-only zvu Rewind stats (never leaves the device)
 */
class LocalStore(context: Context) {
    private val prefs = context.getSharedPreferences("zvu_local_store", Context.MODE_PRIVATE)

    // --- History ---
    fun loadHistory(): List<Track> = parseTracks(prefs.getString(KEY_HISTORY, null))

    fun recordPlay(track: Track) {
        val current = loadHistory().filterNot { it.id == track.id }
        val updated = (listOf(track) + current).take(MAX_HISTORY)
        prefs.edit().putString(KEY_HISTORY, serializeTracks(updated)).apply()
        recordRewindPlay(track)
    }

    fun clearHistory() {
        prefs.edit().remove(KEY_HISTORY).apply()
    }

    // --- Private Local Imports ---
    fun loadLocalTracks(): List<Track> = parseTracks(prefs.getString(KEY_LOCAL_TRACKS, null))

    fun addLocalTrack(track: Track) {
        val current = loadLocalTracks().filterNot { it.id == track.id }
        val updated = listOf(track) + current
        prefs.edit().putString(KEY_LOCAL_TRACKS, serializeTracks(updated)).apply()
    }

    fun removeLocalTrack(trackId: String) {
        val updated = loadLocalTracks().filterNot { it.id == trackId }
        prefs.edit().putString(KEY_LOCAL_TRACKS, serializeTracks(updated)).apply()
    }

    fun setLocalTrackLiked(trackId: String, liked: Boolean) {
        val updated = loadLocalTracks().map { if (it.id == trackId) it.copy(liked = liked) else it }
        prefs.edit().putString(KEY_LOCAL_TRACKS, serializeTracks(updated)).apply()
    }

    // Map local track IDs to playlist kind IDs
    fun getLocalPlaylistTrackIds(kind: Long): Set<String> {
        val obj = runCatching { JSONObject(prefs.getString(KEY_LOCAL_PL_MAP, "{}") ?: "{}") }.getOrDefault(JSONObject())
        val arr = obj.optJSONArray(kind.toString()) ?: return emptySet()
        return buildSet {
            for (i in 0 until arr.length()) {
                val id = arr.optString(i)
                if (id.isNotBlank()) add(id)
            }
        }
    }

    fun addLocalTrackToPlaylist(kind: Long, trackId: String) {
        val obj = runCatching { JSONObject(prefs.getString(KEY_LOCAL_PL_MAP, "{}") ?: "{}") }.getOrDefault(JSONObject())
        val set = getLocalPlaylistTrackIds(kind) + trackId
        obj.put(kind.toString(), JSONArray(set.toList()))
        prefs.edit().putString(KEY_LOCAL_PL_MAP, obj.toString()).apply()
    }

    fun removeLocalTrackFromPlaylist(kind: Long, trackId: String) {
        val obj = runCatching { JSONObject(prefs.getString(KEY_LOCAL_PL_MAP, "{}") ?: "{}") }.getOrDefault(JSONObject())
        val set = getLocalPlaylistTrackIds(kind) - trackId
        obj.put(kind.toString(), JSONArray(set.toList()))
        prefs.edit().putString(KEY_LOCAL_PL_MAP, obj.toString()).apply()
    }

    // --- Local Rewind Stats ---
    private fun recordRewindPlay(track: Track) {
        val totalPlays = prefs.getInt(KEY_REWIND_PLAYS, 0) + 1
        val totalSecs = prefs.getLong(KEY_REWIND_SECS, 0L) + (track.durationMs / 1000L).coerceAtLeast(30L)

        val artistObj = runCatching {
            JSONObject(prefs.getString(KEY_REWIND_ARTISTS, "{}") ?: "{}")
        }.getOrDefault(JSONObject())
        val primaryArtist = track.artists.substringBefore(',').trim().ifBlank { "Unknown" }
        artistObj.put(primaryArtist, artistObj.optLong(primaryArtist, 0L) + (track.durationMs / 1000L).coerceAtLeast(30L))

        val trackObj = runCatching {
            JSONObject(prefs.getString(KEY_REWIND_TRACKS, "{}") ?: "{}")
        }.getOrDefault(JSONObject())
        trackObj.put(track.title, trackObj.optInt(track.title, 0) + 1)

        prefs.edit()
            .putInt(KEY_REWIND_PLAYS, totalPlays)
            .putLong(KEY_REWIND_SECS, totalSecs)
            .putString(KEY_REWIND_ARTISTS, artistObj.toString())
            .putString(KEY_REWIND_TRACKS, trackObj.toString())
            .apply()
    }

    fun getArtistMinutes(artistName: String): Long {
        val artistObj = runCatching {
            JSONObject(prefs.getString(KEY_REWIND_ARTISTS, "{}") ?: "{}")
        }.getOrDefault(JSONObject())
        val target = artistName.substringBefore(',').trim()
        val secs = artistObj.optLong(target, 0L)
        return if (secs > 0L) (secs / 60L).coerceAtLeast(1L) else 0L
    }

    fun loadRewindStats(): RewindStats {
        val plays = prefs.getInt(KEY_REWIND_PLAYS, 0)
        val secs = prefs.getLong(KEY_REWIND_SECS, 0L)

        val artistObj = runCatching {
            JSONObject(prefs.getString(KEY_REWIND_ARTISTS, "{}") ?: "{}")
        }.getOrDefault(JSONObject())
        val topArtists = buildList {
            val keys = artistObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                add(k to (artistObj.optLong(k, 0L) / 60L).coerceAtLeast(1L))
            }
        }.sortedByDescending { it.second }.take(5)

        val trackObj = runCatching {
            JSONObject(prefs.getString(KEY_REWIND_TRACKS, "{}") ?: "{}")
        }.getOrDefault(JSONObject())
        val topTracks = buildList {
            val keys = trackObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                add(k to trackObj.optInt(k, 0))
            }
        }.sortedByDescending { it.second }.take(5)

        return RewindStats(
            totalMinutes = secs / 60L,
            totalPlays = plays,
            topArtists = topArtists,
            topTracks = topTracks,
        )
    }

    private fun serializeTracks(list: List<Track>): String {
        val arr = JSONArray()
        for (t in list) {
            arr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("artists", t.artists)
                    put("album", t.album)
                    put("durationMs", t.durationMs)
                    put("liked", t.liked)
                    if (!t.coverUrl.isNullOrBlank()) put("coverUrl", t.coverUrl)
                    if (!t.localUri.isNullOrBlank()) put("localUri", t.localUri)
                },
            )
        }
        return arr.toString()
    }

    private fun parseTracks(raw: String?): List<Track> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        Track(
                            id = o.optString("id"),
                            title = o.optString("title", "Unknown"),
                            artists = o.optString("artists", "Unknown Artist"),
                            album = o.optString("album", ""),
                            durationMs = o.optLong("durationMs", 0L),
                            liked = o.optBoolean("liked", false),
                            coverUrl = o.optString("coverUrl").takeIf { it.isNotBlank() },
                            localUri = o.optString("localUri").takeIf { it.isNotBlank() },
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val MAX_HISTORY = 60
        private const val KEY_HISTORY = "history_tracks"
        private const val KEY_LOCAL_TRACKS = "local_tracks"
        private const val KEY_LOCAL_PL_MAP = "local_playlist_map"
        private const val KEY_REWIND_PLAYS = "rewind_plays"
        private const val KEY_REWIND_SECS = "rewind_secs"
        private const val KEY_REWIND_ARTISTS = "rewind_artists"
        private const val KEY_REWIND_TRACKS = "rewind_tracks"
    }
}
