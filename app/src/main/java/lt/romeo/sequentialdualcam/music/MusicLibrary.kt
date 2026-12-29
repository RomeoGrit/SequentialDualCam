package lt.romeo.sequentialdualcam.music

import android.content.Context
import kotlinx.coroutines.Dispatchers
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
    val tags: String
)

object MusicLibrary {
    // Pixabay Music API - free, no attribution required
    // Get your free API key at: https://pixabay.com/api/docs/
    private const val API_KEY = "YOUR_PIXABAY_API_KEY_HERE"
    private const val BASE_URL = "https://pixabay.com/api/"

    // Demo tracks for when API is unavailable
    private val demoTracks = listOf(
        MusicTrack(1, "Ramus fonas", "Demo", 180, "", "", "instrumental, calm"),
        MusicTrack(2, "Linksma melodija", "Demo", 210, "", "", "instrumental, upbeat"),
        MusicTrack(3, "Ambient erdvė", "Demo", 240, "", "", "ambient, relaxing"),
        MusicTrack(4, "Švelnus garsas", "Demo", 195, "", "", "soft, gentle"),
        MusicTrack(5, "Energingas", "Demo", 165, "", "", "energetic, positive"),
        MusicTrack(6, "Romantiškas", "Demo", 225, "", "", "romantic, warm")
    )

    suspend fun searchTracks(
        query: String = "instrumental",
        perPage: Int = 30
    ): List<MusicTrack> = withContext(Dispatchers.IO) {
        try {
            if (API_KEY == "YOUR_PIXABAY_API_KEY_HERE") {
                // Return demo tracks when no API key is configured
                return@withContext demoTracks.filter {
                    it.tags.contains(query, ignoreCase = true) ||
                    query.isBlank()
                }.ifEmpty { demoTracks }
            }

            val encodedQuery = URLEncoder.encode(query, "UTF-8")
            val url = URL("$BASE_URL?key=$API_KEY&q=$encodedQuery&media_type=music&per_page=$perPage")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 10000
            conn.readTimeout = 10000

            if (conn.responseCode == 200) {
                val response = conn.inputStream.bufferedReader().readText()
                val tracks = parseTracks(response)
                tracks.ifEmpty { demoTracks }
            } else {
                demoTracks
            }
        } catch (e: Exception) {
            demoTracks
        }
    }

    private fun parseTracks(json: String): List<MusicTrack> {
        val tracks = mutableListOf<MusicTrack>()
        try {
            val obj = JSONObject(json)
            val hits = obj.getJSONArray("hits")
            for (i in 0 until hits.length()) {
                val hit = hits.getJSONObject(i)
                tracks.add(
                    MusicTrack(
                        id = hit.getLong("id"),
                        title = hit.optString("title", "Untitled"),
                        artist = hit.optString("user", "Unknown"),
                        duration = hit.optInt("duration", 0),
                        audioUrl = hit.optString("audio", ""),
                        thumbnailUrl = hit.optString("thumbnail", ""),
                        tags = hit.optString("tags", "")
                    )
                )
            }
        } catch (e: Exception) {
            // Silently fail
        }
        return tracks
    }

    suspend fun downloadTrack(context: Context, track: MusicTrack): File? = withContext(Dispatchers.IO) {
        try {
            if (track.audioUrl.isBlank()) return@withContext null

            val file = File(context.cacheDir, "music_${track.id}.mp3")
            if (file.exists()) return@withContext file

            val url = URL(track.audioUrl)
            val conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = 15000
            conn.readTimeout = 30000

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
