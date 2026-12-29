package lt.romeo.sequentialdualcam.music

import android.media.MediaPlayer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch

@Composable
fun MusicPickerDialog(
    onDismiss: () -> Unit,
    onSelect: (MusicTrack) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tracks by remember { mutableStateOf<List<MusicTrack>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("instrumental") }
    var previewPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var previewTrackId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(searchQuery) {
        isLoading = true
        tracks = MusicLibrary.searchTracks(searchQuery)
        isLoading = false
    }

    DisposableEffect(Unit) {
        onDispose {
            previewPlayer?.release()
        }
    }

    Dialog(
        onDismissRequest = {
            previewPlayer?.release()
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Pasirink muziką",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = {
                        previewPlayer?.release()
                        onDismiss()
                    }) {
                        Icon(Icons.Filled.Close, contentDescription = "Uždaryti")
                    }
                }

                // Search bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Ieškoti takelių...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )

                // Quick filters
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = searchQuery == "instrumental",
                        onClick = { searchQuery = "instrumental" },
                        label = { Text("Instrumentinė") }
                    )
                    FilterChip(
                        selected = searchQuery == "ambient",
                        onClick = { searchQuery = "ambient" },
                        label = { Text("Ambient") }
                    )
                    FilterChip(
                        selected = searchQuery == "upbeat",
                        onClick = { searchQuery = "upbeat" },
                        label = { Text("Linksma") }
                    )
                    FilterChip(
                        selected = searchQuery == "calm",
                        onClick = { searchQuery = "calm" },
                        label = { Text("Rami") }
                    )
                }

                // Track list
                if (isLoading) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else if (tracks.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "Takelių nerasta",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        items(tracks) { track ->
                            MusicTrackItem(
                                track = track,
                                isPreviewing = previewTrackId == track.id,
                                onPreview = {
                                    if (track.audioUrl.isBlank()) return@MusicTrackItem
                                    previewPlayer?.release()
                                    previewPlayer = try {
                                        MediaPlayer().apply {
                                            setDataSource(track.audioUrl)
                                            prepareAsync()
                                            setOnPreparedListener { it.start() }
                                            setOnCompletionListener {
                                                previewTrackId = null
                                            }
                                            setOnErrorListener { _, _, _ ->
                                                previewTrackId = null
                                                true
                                            }
                                        }
                                    } catch (e: Exception) {
                                        null
                                    }
                                    previewTrackId = track.id
                                },
                                onStopPreview = {
                                    previewPlayer?.pause()
                                    previewTrackId = null
                                },
                                onSelect = {
                                    previewPlayer?.release()
                                    previewPlayer = null
                                    if (track.audioUrl.isNotBlank()) {
                                        onSelect(track)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MusicTrackItem(
    track: MusicTrack,
    isPreviewing: Boolean,
    onPreview: () -> Unit,
    onStopPreview: () -> Unit,
    onSelect: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable { onSelect() },
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Play/Stop button
            FilledTonalIconButton(
                onClick = { if (isPreviewing) onStopPreview() else onPreview() },
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    if (isPreviewing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPreviewing) "Sustabdyti" else "Klausytis"
                )
            }

            Spacer(Modifier.width(12.dp))

            // Track info
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    track.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
                Text(
                    "${track.artist} • ${formatDuration(track.duration)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (track.tags.isNotBlank()) {
                    Text(
                        track.tags.split(",").take(3).joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                }
            }

            Spacer(Modifier.width(8.dp))

            // Select button
            Button(
                onClick = onSelect,
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text("Pasirinkti", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

private fun formatDuration(seconds: Int): String {
    val min = seconds / 60
    val sec = seconds % 60
    return "%d:%02d".format(min, sec)
}
