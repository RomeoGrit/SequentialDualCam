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
        // FreeToUse official API (no key needed, direct MP3 files).
        // Falls back to Archive.org on any failure.
        try {
            val freeTracks = searchFreeToUse(query, perPage, randomize)
            if (freeTracks.isNotEmpty()) return@withContext freeTracks
        } catch (e: Exception) {
            android.util.Log.w("MusicLibrary", "FreeToUse search failed, falling back", e)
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

    private suspend fun searchFreeToUse(
        query: String,
        perPage: Int,
        randomize: Boolean
    ): List<MusicTrack> = withContext(Dispatchers.IO) {
        val safeQuery = query.trim().ifBlank { "instrumental" }
        val encoded = URLEncoder.encode(safeQuery, "UTF-8")
        val order = if (randomize) "random" else "release_date"
        val url = URL(
            "https://api.freetouse.com/v3/music/tracks/search" +
                "?query=$encoded&limit=20&order=$order"
        )
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.setRequestProperty("Accept", "application/json")
        conn.setRequestProperty("User-Agent", "SequentialDualCam/1.0")
        conn.connectTimeout = 20000
        conn.readTimeout = 20000
        try {
        if (conn.responseCode != 200) {
            throw IllegalStateException("FreeToUse API error: HTTP ${conn.responseCode}")
        }
        val json = JSONObject(conn.inputStream.bufferedReader().readText())
        val data = json.optJSONArray("data") ?: return@withContext emptyList()

        val parsed = mutableListOf<Pair<MusicTrack, Boolean>>()
        for (i in 0 until data.length()) {
            val hit = data.getJSONObject(i)
            if (hit.optBoolean("is_premium", false)) continue
            val audioUrl = hit.optJSONObject("files")?.optString("mp3", "") ?: ""
            if (audioUrl.isBlank()) continue
            var artist = ""
            hit.optJSONArray("artists")?.let { artists ->
                if (artists.length() > 0) {
                    val first = artists.optJSONArray(0)
                    artist = first?.optJSONObject(1)?.optString("name", "") ?: ""
                }
            }
            val tagNames = mutableListOf<String>()
            hit.optJSONArray("tags")?.let { tags ->
                for (j in 0 until tags.length()) {
                    tags.optJSONArray(j)?.optString(1)?.let { tagNames.add(it) }
                }
            }
            val genre = hit.optString("genre", "")
            if (genre.isNotBlank()) tagNames.add(0, genre)
            val instrumental = hit.isNull("lyrics") || hit.optString("lyrics", "").isBlank()
            parsed.add(
                MusicTrack(
                    id = hit.optString("id", "").hashCode().toLong(),
                    title = hit.optString("title", "Be pavadinimo").ifBlank { "Be pavadinimo" },
                    artist = artist.ifBlank { "Nežinomas atlikėjas" },
                    duration = hit.optDouble("duration", 0.0).toInt(),
                    audioUrl = audioUrl,
                    thumbnailUrl = hit.optJSONObject("thumbnails")?.optString("sm", "") ?: "",
                    tags = tagNames.distinct().take(4).joinToString(", "),
                    license = "FreeToUse",
                    source = "FreeToUse"
                ) to instrumental
            )
        }
        val instrumentalOnly = parsed.filter { it.second }.map { it.first }
        (if (instrumentalOnly.isNotEmpty()) instrumentalOnly else parsed.map { it.first })
            .take(perPage)
        } finally {
            conn.disconnect()
        }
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
        try {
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
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchResultCount(safeQuery: String): Int {
        var conn: HttpURLConnection? = null
        return try {
            val encoded = URLEncoder.encode(
                "mediatype:audio AND (title:($safeQuery) OR description:($safeQuery)) AND collection:opensource_audio",
                "UTF-8"
            )
            val url = URL("$SEARCH_URL?q=$encoded&rows=1&output=json")
            conn = url.openConnection() as HttpURLConnection
            conn!!.setRequestProperty("Accept", "application/json")
            conn!!.setRequestProperty("User-Agent", "SequentialDualCam/1.0")
            conn!!.connectTimeout = 15000
            conn!!.readTimeout = 15000
            if (conn!!.responseCode != 200) return 0
            val response = JSONObject(conn!!.inputStream.bufferedReader().readText())
            response.optJSONObject("response")?.optInt("numFound", 0) ?: 0
        } catch (e: Exception) {
            0
        } finally {
            conn?.disconnect()
        }
    }

    private fun fetchTrack(identifier: String, doc: JSONObject): MusicTrack? {
        val metaUrl = URL(METADATA_URL + URLEncoder.encode(identifier, "UTF-8"))
        val conn = metaUrl.openConnection() as HttpURLConnection
        conn.setRequestProperty("Accept", "application/json")
        conn.setRequestProperty("User-Agent", "SequentialDualCam/1.0")
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        try {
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
        } finally {
            conn.disconnect()
        }
    }

    suspend fun downloadTrack(context: Context, track: MusicTrack): File? = withContext(Dispatchers.IO) {
        if (track.audioUrl.isBlank()) return@withContext null

        val file = File(context.cacheDir, "music_${track.id}.mp3")
        if (file.exists() && file.length() > 0L) return@withContext file

        val partFile = File(context.cacheDir, "music_${track.id}.mp3.part")
        var conn: HttpURLConnection? = null
        try {
            partFile.delete()
            val url = URL(track.audioUrl)
            conn = url.openConnection() as HttpURLConnection
            conn!!.connectTimeout = 15000
            conn!!.readTimeout = 60000

            if (conn!!.responseCode != 200) {
                partFile.delete()
                return@withContext null
            }
            partFile.outputStream().use { output ->
                conn!!.inputStream.copyTo(output)
            }
            if (partFile.length() == 0L) {
                partFile.delete()
                return@withContext null
            }
            if (!partFile.renameTo(file)) {
                partFile.copyTo(file, overwrite = true)
                partFile.delete()
            }
            file
        } catch (e: Exception) {
            partFile.delete()
            null
        } finally {
            conn?.disconnect()
        }
    }
}
