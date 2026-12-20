package dev.zvu.music.data

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class YandexMusicClient(private val token: String) {
    private val http: OkHttpClient = SharedHttp.client

    var uid: Long = 0L
        private set
    var userName: String = ""
        private set

    private val authHeader: String = "OAuth ${token.trim()}"

    private fun apiRequest(url: String): Request.Builder =
        Request.Builder()
            .url(url)
            .header("Authorization", authHeader)
            .header("X-Yandex-Music-Client", CLIENT_HEADER)

    suspend fun connect(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val body = executeJson(apiRequest("$API_BASE/account/status").build())
            val account = body.getJSONObject("result").getJSONObject("account")
            uid = account.getLong("uid")
            userName = account.optString("displayName")
                .takeIf { it.isNotBlank() && it != "null" }
                ?: account.optString("login")
                    .takeIf { it.isNotBlank() && it != "null" }
                ?: "uid:$uid"
        }
    }

    suspend fun getMyWave(queueTrackId: String? = null): Result<WaveBatch> = withContext(Dispatchers.IO) {
        runCatching {
            val url = buildString {
                append("$API_BASE/rotor/station/user:onyourwave/tracks?settings2=true")
                if (!queueTrackId.isNullOrBlank()) {
                    append("&queue=$queueTrackId")
                }
            }
            val result = executeJson(apiRequest(url).build()).getJSONObject("result")
            val batchId = result.optString("batchId", "")
            val sequence = result.optJSONArray("sequence") ?: JSONArray()
            val tracks = buildList {
                for (i in 0 until sequence.length()) {
                    val item = sequence.optJSONObject(i) ?: continue
                    val rawTrack = item.optJSONObject("track") ?: continue
                    add(parseTrack(rawTrack))
                }
            }
            WaveBatch(batchId = batchId, tracks = tracks)
        }
    }

    suspend fun sendRotorFeedback(
        batchId: String,
        eventType: String,
        trackId: String,
        totalPlayedSecs: Double = 0.0,
    ) = withContext(Dispatchers.IO) {
        if (batchId.isBlank()) return@withContext
        runCatching {
            val payload = JSONObject().apply {
                put("type", eventType)
                put("timestamp", System.currentTimeMillis() / 1000L)
                put("trackId", trackId)
                put("totalPlayedSeconds", totalPlayedSecs)
            }.toString()
            val req = apiRequest("$API_BASE/rotor/station/user:onyourwave/feedback?batch-id=$batchId")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()
            http.newCall(req).execute().use { /* fire and forget */ }
        }
    }

    suspend fun getLikedTracks(): Result<List<Track>> = withContext(Dispatchers.IO) {
        runCatching {
            val json = executeJson(apiRequest("$API_BASE/users/$uid/likes/tracks").build())
            val library = json.getJSONObject("result").getJSONObject("library")
            val arr = library.optJSONArray("tracks") ?: JSONArray()
            val ids = buildList {
                val limit = minOf(arr.length(), 250)
                for (i in 0 until limit) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    if (id.isNotBlank()) add(id)
                }
            }
            if (ids.isEmpty()) return@runCatching emptyList()
            fetchTracksByIds(ids).map { it.copy(liked = true) }
        }
    }

    private fun fetchTracksByIds(ids: List<String>): List<Track> {
        val result = ArrayList<Track>(ids.size)
        for (chunk in ids.chunked(100)) {
            val form = FormBody.Builder()
                .add("track-ids", chunk.joinToString(","))
                .build()
            val json = executeJson(apiRequest("$API_BASE/tracks").post(form).build())
            val arr = json.optJSONArray("result") ?: continue
            for (i in 0 until arr.length()) {
                val raw = arr.optJSONObject(i) ?: continue
                result.add(parseTrack(raw))
            }
        }
        return result
    }

    suspend fun getPlaylists(): Result<List<Playlist>> = withContext(Dispatchers.IO) {
        runCatching {
            val json = executeJson(apiRequest("$API_BASE/users/$uid/playlists/list").build())
            val arr = json.optJSONArray("result") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val p = arr.optJSONObject(i) ?: continue
                    val owner = p.optJSONObject("owner")
                    add(
                        Playlist(
                            kind = p.getLong("kind"),
                            ownerUid = owner?.optLong("uid", uid) ?: uid,
                            title = p.optString("title", "Playlist"),
                            trackCount = p.optLong("trackCount", 0L),
                        ),
                    )
                }
            }
        }
    }

    suspend fun getPlaylistTracks(ownerUid: Long, kind: Long): Result<List<Track>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val json = executeJson(
                    apiRequest("$API_BASE/users/$ownerUid/playlists/$kind").build(),
                )
                val arr = json.getJSONObject("result").optJSONArray("tracks") ?: JSONArray()
                buildList {
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val rawTrack = item.optJSONObject("track") ?: continue
                        add(parseTrack(rawTrack))
                    }
                }
            }
        }

    suspend fun search(query: String): Result<List<Track>> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "$API_BASE/search".toHttpUrl().newBuilder()
                .addQueryParameter("text", query)
                .addQueryParameter("type", "track")
                .addQueryParameter("page", "0")
                .build()
            val json = executeJson(apiRequest(url.toString()).build())
            val tracksObj = json.getJSONObject("result").optJSONObject("tracks") ?: return@runCatching emptyList()
            val results = tracksObj.optJSONArray("results") ?: return@runCatching emptyList()
            buildList {
                for (i in 0 until results.length()) {
                    val raw = results.optJSONObject(i) ?: continue
                    add(parseTrack(raw))
                }
            }
        }
    }

    suspend fun likeTrack(trackId: String, like: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val action = if (like) "add-multiple" else "remove"
            val form = FormBody.Builder()
                .add("track-ids", trackId)
                .build()
            val req = apiRequest("$API_BASE/users/$uid/likes/tracks/$action")
                .post(form)
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("Like request failed (${resp.code})")
                }
            }
        }
    }

    suspend fun getStreamUrl(trackId: String, quality: AudioQuality): Result<Pair<String, String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val json = executeJson(
                    apiRequest("$API_BASE/tracks/$trackId/download-info").build(),
                )
                val arr = json.optJSONArray("result") ?: JSONArray()
                if (arr.length() == 0) {
                    throw IOException("No stream info for track $trackId")
                }

                data class Candidate(
                    val codec: String,
                    val bitrate: Int,
                    val downloadInfoUrl: String,
                    val score: Int,
                )

                val candidates = buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val codec = obj.optString("codec", "mp3")
                        val bitrate = obj.optInt("bitrateInKbps", 128)
                        val infoUrl = obj.optString("downloadInfoUrl")
                        if (infoUrl.isBlank()) continue
                        val bonus = when (codec) {
                            "flac" -> 2000
                            "mp3" -> 1000
                            else -> 0
                        }
                        add(Candidate(codec, bitrate, infoUrl, bonus + bitrate))
                    }
                }.sortedBy { it.score }

                if (candidates.isEmpty()) throw IOException("No playable stream candidates")

                val chosen = when (quality) {
                    AudioQuality.HIGH -> candidates.last()
                    AudioQuality.MEDIUM -> candidates.lastOrNull { it.bitrate <= 192 }
                        ?: candidates[candidates.size / 2]
                    AudioQuality.LOW -> candidates.first()
                }

                val xml = http.newCall(apiRequest(chosen.downloadInfoUrl).build()).execute().use { resp ->
                    if (!resp.isSuccessful) throw IOException("Failed to fetch stream XML (${resp.code})")
                    resp.body?.string() ?: throw IOException("Empty XML body")
                }

                val host = extractXmlTag(xml, "host") ?: throw IOException("Missing host")
                val path = extractXmlTag(xml, "path") ?: throw IOException("Missing path")
                val ts = extractXmlTag(xml, "ts") ?: throw IOException("Missing ts")
                val s = extractXmlTag(xml, "s") ?: throw IOException("Missing s")

                val pathTrimmed = path.removePrefix("/")
                val sign = md5Hex("$MP3_SIGN_SALT$pathTrimmed$s")
                val label = "${chosen.codec.uppercase()} ${chosen.bitrate}k"
                "https://$host/get-mp3/$sign/$ts$path" to label
            }
        }

    suspend fun getLyrics(trackId: String, artist: String, title: String): List<LyricLine> =
        withContext(Dispatchers.IO) {
            // 1. Try lrclib.net for accurate synced LRC lyrics
            val primaryArtist = artist.substringBefore(',').trim()
            runCatching {
                val url = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
                    .addQueryParameter("artist_name", primaryArtist)
                    .addQueryParameter("track_name", title)
                    .build()
                val req = Request.Builder().url(url).build()
                http.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val text = resp.body?.string().orEmpty()
                        val json = JSONObject(text)
                        val synced = json.optString("syncedLyrics")
                        if (synced.isNotBlank() && synced != "null") {
                            val parsed = parseLrc(synced)
                            if (parsed.isNotEmpty()) return@withContext parsed
                        }
                    }
                }
            }

            // 2. Try Yandex LRC endpoint (HMAC-SHA256 signed)
            runCatching {
                val ts = System.currentTimeMillis() / 1000L
                val sign = hmacSha256Base64("$trackId$ts", LYRICS_SECRET)
                val url = "$API_BASE/tracks/$trackId/lyrics".toHttpUrl().newBuilder()
                    .addQueryParameter("format", "LRC")
                    .addQueryParameter("timeStamp", ts.toString())
                    .addQueryParameter("sign", sign)
                    .build()
                val json = executeJson(apiRequest(url.toString()).build())
                val dlUrl = json.optJSONObject("result")?.optString("downloadUrl")
                if (!dlUrl.isNullOrBlank() && dlUrl != "null") {
                    val lrcText = http.newCall(Request.Builder().url(dlUrl).build()).execute().use { resp ->
                        if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
                    }
                    val parsed = parseLrc(lrcText)
                    if (parsed.isNotEmpty()) return@withContext parsed
                }
            }

            // 3. Fallback to plain lyrics via supplement
            runCatching {
                val json = executeJson(apiRequest("$API_BASE/tracks/$trackId/supplement").build())
                val full = json.optJSONObject("result")
                    ?.optJSONObject("lyrics")
                    ?.optString("fullLyrics")
                if (!full.isNullOrBlank() && full != "null") {
                    return@withContext full.lines().map { LyricLine(timeMs = null, text = it) }
                }
            }

            emptyList()
        }

    private fun executeJson(request: Request): JSONObject {
        http.newCall(request).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw when (resp.code) {
                    401, 403 -> IOException("Token rejected (${resp.code}). Please check your Yandex OAuth token.")
                    else -> IOException("API error ${resp.code}")
                }
            }
            return JSONObject(bodyStr)
        }
    }

    private fun parseTrack(raw: JSONObject): Track {
        val artistsArr = raw.optJSONArray("artists") ?: JSONArray()
        val artists = buildList {
            for (i in 0 until artistsArr.length()) {
                val name = artistsArr.optJSONObject(i)?.optString("name")
                if (!name.isNullOrBlank()) add(name)
            }
        }.joinToString(", ").ifBlank { "Unknown Artist" }

        val albumsArr = raw.optJSONArray("albums")
        val firstAlbum = if (albumsArr != null && albumsArr.length() > 0) albumsArr.optJSONObject(0) else null
        val rawCover = raw.optString("coverUri").takeIf { it.isNotBlank() && it != "null" }
            ?: firstAlbum?.optString("coverUri")?.takeIf { it.isNotBlank() && it != "null" }

        val coverUrl = rawCover?.let { uri ->
            val clean = uri.removePrefix("https://")
                .removePrefix("http://")
                .replace("%%", "200x200")
            "https://$clean"
        }

        val idVal = raw.opt("id")
        val id = idVal?.toString()?.trim('"') ?: ""

        return Track(
            id = id,
            title = raw.optString("title", "Unknown"),
            artists = artists,
            album = firstAlbum?.optString("title", "").orEmpty(),
            durationMs = raw.optLong("durationMs", 0L),
            liked = false,
            coverUrl = coverUrl,
        )
    }

    private fun extractXmlTag(xml: String, tag: String): String? {
        val open = "<$tag>"
        val close = "</$tag>"
        val start = xml.indexOf(open)
        if (start < 0) return null
        val contentStart = start + open.length
        val end = xml.indexOf(close, contentStart)
        if (end < 0) return null
        return xml.substring(contentStart, end)
    }

    private fun md5Hex(input: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            sb.append(String.format("%02x", b))
        }
        return sb.toString()
    }

    private fun hmacSha256Base64(message: String, secret: ByteArray): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret, "HmacSHA256"))
        val raw = mac.doFinal(message.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(raw, Base64.NO_WRAP)
    }

    private fun parseLrc(raw: String): List<LyricLine> {
        val lines = mutableListOf<LyricLine>()
        for (line in raw.lines()) {
            val trimmed = line.trim()
            if (!trimmed.startsWith('[')) continue
            val closeIdx = trimmed.indexOf(']')
            if (closeIdx <= 1) continue
            val ts = trimmed.substring(1, closeIdx)
            val text = trimmed.substring(closeIdx + 1).trim()
            val timeMs = parseLrcTimestamp(ts) ?: continue
            if (text.isNotEmpty()) {
                lines.add(LyricLine(timeMs = timeMs, text = text))
            }
        }
        return lines
    }

    private fun parseLrcTimestamp(ts: String): Long? {
        val colonIdx = ts.indexOf(':')
        if (colonIdx <= 0) return null
        val mins = ts.substring(0, colonIdx).toLongOrNull() ?: return null
        val rest = ts.substring(colonIdx + 1)
        val dotIdx = rest.indexOf('.')
        val secs: Long
        val fracMs: Long
        if (dotIdx >= 0) {
            secs = rest.substring(0, dotIdx).toLongOrNull() ?: return null
            val f = rest.substring(dotIdx + 1)
            fracMs = when (f.length) {
                0 -> 0L
                1 -> (f.toLongOrNull() ?: return null) * 100L
                2 -> (f.toLongOrNull() ?: return null) * 10L
                else -> f.substring(0, 3).toLongOrNull() ?: return null
            }
        } else {
            secs = rest.toLongOrNull() ?: return null
            fracMs = 0L
        }
        return (mins * 60L + secs) * 1000L + fracMs
    }

    companion object {
        const val OAUTH_URL =
            "https://oauth.yandex.ru/authorize?response_type=token&client_id=23cabbbdc6cd418abb4b39c32c41195d"
        private const val API_BASE = "https://api.music.yandex.net"
        private const val CLIENT_HEADER = "YandexMusicAndroid/24023621"
        private val LYRICS_SECRET = "p93jhgh689SBReK6ghtw62qc".toByteArray(Charsets.UTF_8)
        private const val MP3_SIGN_SALT = "XGRlBW9FXlekgbPrRHuSiA"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
