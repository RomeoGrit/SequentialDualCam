package lt.romeo.sequentialdualcam.music

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class MusicTrack(
    val id: Long,
    val title: String,
    val artist: String,
    val duration: Int,
    val audioUrl: String,
    val thumbnailUrl: String,
    val tags: String,
    val license: String = "",
    val source: String = ""
)

object MusicLibrary {
    // Internet Archive: free, no API key needed, generous rate limits.
    // https://archive.org/advancedsearch.php
    private const val SEARCH_URL = "https://archive.org/advancedsearch.php"
    private const val METADATA_URL = "https://archive.org/metadata/"
    private const val DOWNLOAD_URL = "https://archive.org/download/"

    private val cache = mutableMapOf<String, List<MusicTrack>>()

    suspend fun searchTracks(
        query: String = "instrumental",
        perPage: Int = 12,
        randomize: Boolean = false,
        pixabayKey: String? = null
    ): List<MusicTrack> = withContext(Dispatchers.IO) {
        // Pixabay music via its search bootstrap endpoint (no API key
        // needed; the official API does not expose playable audio URLs).
        // Falls back to Archive.org on any failure.
        try {
            val pixabayTracks = searchPixabayBootstrap(query, perPage)
            if (pixabayTracks.isNotEmpty()) return@withContext pixabayTracks
        } catch (e: Exception) {
            android.util.Log.w("MusicLibrary", "Pixabay bootstrap failed, falling back", e)
        }
        val key = query.lowercase().trim()
        if (!randomize) {
            cache[key]?.let { return@withContext it }
        }

        val safeQuery = query.trim().ifBlank { "instrumental" }
        val pages = if (randomize) {
            val total = fetchResultCount(safeQuery)
            val totalPages = if (total > 0) (total + 13) / 14 else 1
            val randomPage = if (totalPages > 1) {
                kotlin.random.Random.nextInt(totalPages) + 1
            } else {
                1
            }
            if (randomPage == 1) listOf(1) else listOf(randomPage, 1)
        } else {
            listOf(1)
        }

        var lastError: Exception? = null
        for (page in pages) {
            try {
                val tracks = fetchPage(safeQuery, page, perPage)
                if (tracks.isNotEmpty()) {
                    if (!randomize) cache[key] = tracks
                    return@withContext tracks
                }
            } catch (e: Exception) {
                android.util.Log.w("MusicLibrary", "fetchPage $page failed", e)
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Archive.org search returned no tracks")
    }

    private suspend fun searchPixabayBootstrap(
        query: String,
        perPage: Int
    ): List<MusicTrack> = withContext(Dispatchers.IO) {
        val slug = URLEncoder.encode(query.trim().ifBlank { "instrumental" }, "UTF-8")
            .replace("+", "%20")
        val url = URL("https://pixabay.com/music/search/$slug/")
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.setRequestProperty("Accept", "application/json")
        conn.setRequestProperty("X-Fetch-Bootstrap", "1")
        conn.setRequestProperty("Referer", "https://pixabay.com/music/")
        conn.setRequestProperty(
            "User-Agent",
            "Mozilla/5.0 (Linux; Android 14; SM-A546B) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
        )
        conn.connectTimeout = 20000
        conn.readTimeout = 20000
        if (conn.responseCode != 200) {
            throw IllegalStateException("Pixabay bootstrap error: HTTP ${conn.responseCode}")
        }
        val body = conn.inputStream.bufferedReader().readText()
        val tracks = mutableListOf<MusicTrack>()
        val seenUrls = mutableSetOf<String>()

        fun absolute(urlValue: String): String {
            return when {
                urlValue.startsWith("//") -> "https:$urlValue"
                urlValue.startsWith("/") -> "https://pixabay.com$urlValue"
                else -> urlValue
            }
        }

        fun looksLikeAudioUrl(value: String): Boolean {
            val lower = value.lowercase()
            return (lower.contains(".mp3") || lower.contains("cdn.pixabay.com/audio")) &&
                (lower.startsWith("http") || lower.startsWith("//") || lower.startsWith("/"))
        }

        fun collect(node: Any?) {
            when (node) {
                is JSONObject -> {
                    var audioUrl: String? = null
                    var title = ""
                    var artist = ""
                    var duration = 0
                    val keys = node.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val v = node.opt(k)
                        if (v is String) {
                            val lk = k.lowercase()
                            if ((lk.contains("audio") || lk == "url" || lk == "mp3" || lk.contains("preview")) &&
                                looksLikeAudioUrl(v)
                            ) {
                                audioUrl = absolute(v)
                            }
                            when (lk) {
                                "title", "name" -> if (title.isBlank()) title = v
                                "author", "user", "artist", "username" ->
                                    if (artist.isBlank()) artist = v
                            }
                        } else if (v is Number) {
                            val lk = k.lowercase()
                            if (lk.contains("duration") || lk == "length") {
                                val raw = v.toLong()
                                duration = if (raw > 10000) (raw / 1000).toInt() else raw.toInt()
                            }
                        }
                    }
                    val url = audioUrl
                    if (url != null && seenUrls.add(url)) {
                        tracks.add(
                            MusicTrack(
                                id = url.hashCode().toLong(),
                                title = title.ifBlank { "Be pavadinimo" },
                                artist = artist.ifBlank { "Nežinomas atlikėjas" },
                                duration = duration,
                                audioUrl = url,
                                thumbnailUrl = "",
                                tags = "instrumental",
                                license = "Pixabay",
                                source = "Pixabay"
                            )
                        )
                    }
                    val childKeys = node.keys()
                    while (childKeys.hasNext()) {
                        collect(node.opt(childKeys.next()))
                    }
                }
                is org.json.JSONArray -> {
                    for (i in 0 until node.length()) collect(node.opt(i))
                }
            }
        }

        val trimmed = body.trim()
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            try {
                collect(JSONObject(trimmed))
            } catch (e: Exception) {
                // Fall through to regex extraction below.
            }
        }
        if (tracks.isEmpty()) {
            val regex = Regex("""(?:"|')(//cdn\.pixabay\.com/audio/[^"'\s]+?\.mp3|https://cdn\.pixabay\.com/audio/[^"'\s]+?\.mp3)""")
            for (match in regex.findAll(body)) {
                val url = absolute(match.groupValues[1])
                if (seenUrls.add(url)) {
                    tracks.add(
                        MusicTrack(
                            id = url.hashCode().toLong(),
                            title = "Be pavadinimo",
                            artist = "Nežinomas atlikėjas",
                            duration = 0,
                            audioUrl = url,
                            thumbnailUrl = "",
                            tags = "instrumental",
                            license = "Pixabay"
                        )
                    )
                }
            }
        }
        tracks.take(perPage)
    }

    private suspend fun fetchPage(
        safeQuery: String,
        page: Int,
        perPage: Int
    ): List<MusicTrack> {
        val encoded = URLEncoder.encode(
            "mediatype:audio AND (title:($safeQuery) OR description:($safeQuery)) AND collection:opensource_audio",
            "UTF-8"
        )
        val url = URL(
            "$SEARCH_URL?q=$encoded" +
                "&fl[]=identifier&fl[]=title&fl[]=creator" +
                "&rows=14&page=$page&output=json"
        )
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.setRequestProperty("Accept", "application/json")
        conn.setRequestProperty("User-Agent", "SequentialDualCam/1.0")
        conn.connectTimeout = 20000
        conn.readTimeout = 20000

        if (conn.responseCode != 200) {
            throw IllegalStateException("Archive.org search error: HTTP ${conn.responseCode}")
        }
        val response = conn.inputStream.bufferedReader().readText()
        val docs = JSONObject(response)
            .optJSONObject("response")?.optJSONArray("docs") ?: return emptyList()

        return coroutineScope {
            (0 until docs.length()).map { i ->
                val doc = docs.getJSONObject(i)
                async {
                    val identifier = doc.optString("identifier", "")
                    if (identifier.isBlank()) null else {
                        runCatching { fetchTrack(identifier, doc) }.getOrNull()
                    }
                }
            }.awaitAll()
        }.filterNotNull().take(perPage)
    }

    private fun fetchResultCount(safeQuery: String): Int {
        return try {
            val encoded = URLEncoder.encode(
                "mediatype:audio AND (title:($safeQuery) OR description:($safeQuery)) AND collection:opensource_audio",
                "UTF-8"
            )
            val url = URL("$SEARCH_URL?q=$encoded&rows=1&output=json")
            val conn = url.openConnection() as HttpURLConnection
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", "SequentialDualCam/1.0")
            conn.connectTimeout = 15000
            conn.readTimeout = 15000
            if (conn.responseCode != 200) return 0
            val response = JSONObject(conn.inputStream.bufferedReader().readText())
            response.optJSONObject("response")?.optInt("numFound", 0) ?: 0
        } catch (e: Exception) {
            0
        }
    }

    private fun fetchTrack(identifier: String, doc: JSONObject): MusicTrack? {
        val metaUrl = URL(METADATA_URL + URLEncoder.encode(identifier, "UTF-8"))
        val conn = metaUrl.openConnection() as HttpURLConnection
        conn.setRequestProperty("Accept", "application/json")
        conn.setRequestProperty("User-Agent", "SequentialDualCam/1.0")
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        if (conn.responseCode != 200) return null

        val json = JSONObject(conn.inputStream.bufferedReader().readText())
        val files = json.optJSONArray("files") ?: return null
        var mp3File: JSONObject? = null
        var mp3Size = -1L
        for (i in 0 until files.length()) {
            val f = files.getJSONObject(i)
            val format = f.optString("format", "")
            if (format == "MP3" || format == "VBR MP3") {
                val size = f.optLong("size", 0L)
                if (size > mp3Size) {
                    mp3Size = size
                    mp3File = f
                }
            }
        }
        val file = mp3File ?: return null
        val fileName = file.optString("name", "")
        if (fileName.isBlank()) return null
        val encodedName = URLEncoder.encode(fileName, "UTF-8").replace("+", "%20")
        val metadata = json.optJSONObject("metadata")
        val licenseUrl = metadata?.optString("licenseurl", "") ?: ""
        val license = when {
            licenseUrl.contains("publicdomain", ignoreCase = true) -> "CC0"
            licenseUrl.contains("creativecommons.org/licenses/by-nc", ignoreCase = true) -> "CC BY-NC"
            licenseUrl.contains("creativecommons.org/licenses/by-sa", ignoreCase = true) -> "CC BY-SA"
            licenseUrl.contains("creativecommons.org/licenses/by", ignoreCase = true) -> "CC BY"
            else -> ""
        }
        return MusicTrack(
            id = identifier.hashCode().toLong(),
            title = doc.optString("title", identifier).ifBlank { identifier },
            artist = doc.optString("creator", "").ifBlank {
                metadata?.optString("creator", "")?.ifBlank { "Nežinomas atlikėjas" } ?: "Nežinomas atlikėjas"
            },
            duration = file.optString("length", "0").toIntOrNull() ?: 0,
            audioUrl = DOWNLOAD_URL + URLEncoder.encode(identifier, "UTF-8") + "/" + encodedName,
            thumbnailUrl = "",
            tags = "instrumental",
            license = license,
            source = "Archive.org"
        )
    }

    suspend fun downloadTrack(context: Context, track: MusicTrack): File? = withContext(Dispatchers.IO) {
        try {
            if (track.audioUrl.isBlank()) return@withContext null

            val file = File(context.cacheDir, "music_${track.id}.mp3")
            if (file.exists() && file.length() > 0L) return@withContext file

            val url = URL(track.audioUrl)
            val conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = 15000
            conn.readTimeout = 60000

            if (conn.responseCode == 200) {
                file.outputStream().use { output ->
                    conn.inputStream.copyTo(output)
                }
                file
            } else {
                null
            }
        } catch (e: Exception) {
            null
        }
    }
}
