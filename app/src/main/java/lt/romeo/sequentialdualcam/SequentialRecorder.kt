package lt.romeo.sequentialdualcam

import android.content.Context
import android.view.Surface
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class RecordingResult(
    val file: File,
    val durationMs: Long,
    val error: Throwable? = null
)

class RecordingHandle internal constructor(
    private val recording: Recording,
    val result: CompletableDeferred<RecordingResult>
) {
    fun stop() {
        runCatching { recording.stop() }
    }
}

/**
 * Single-camera CameraX recording used twice in sequence: first one lens,
 * then the other. No simultaneous dual-camera support is required.
 */
class SequentialRecorder(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val previewView: PreviewView
) {
    private var provider: ProcessCameraProvider? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var camera: Camera? = null

    var currentLens: Int = CameraSelector.LENS_FACING_BACK
        private set

    suspend fun init() {
        provider = withContext(Dispatchers.Main) {
            ProcessCameraProvider.getInstance(context).get()
        }
    }

    fun hasLens(lensFacing: Int): Boolean {
        val available = provider?.availableCameraInfos ?: return false
        return available.any { info ->
            info.lensFacing == lensFacing
        }
    }

    suspend fun bind(lensFacing: Int, targetView: PreviewView = previewView) {
        withContext(Dispatchers.Main) {
            val cameraProvider = provider ?: init().let { provider!! }
            currentLens = lensFacing
            cameraProvider.unbindAll()

            val preview = Preview.Builder()
                .setTargetAspectRatio(AspectRatio.RATIO_16_9)
                .build()
                .also { it.setSurfaceProvider(targetView.surfaceProvider) }

            val recorder = Recorder.Builder()
                .setQualitySelector(
                    QualitySelector.from(
                        Quality.HD,
                        FallbackStrategy.higherQualityOrLowerThan(Quality.HD)
                    )
                )
                .build()
            val capture = VideoCapture.withOutput(recorder)
            capture.targetRotation = targetView.display?.rotation ?: Surface.ROTATION_0
            videoCapture = capture

            targetView.scaleType = PreviewView.ScaleType.FILL_CENTER

            val selector = CameraSelector.Builder()
                .requireLensFacing(lensFacing)
                .build()

            camera = cameraProvider.bindToLifecycle(
                lifecycleOwner,
                selector,
                preview,
                capture
            )
        }
    }

    private suspend fun ensureBound() {
        if (provider == null) init()
        if (videoCapture == null) bind(currentLens)
    }

    suspend fun switchTo(lensFacing: Int, targetView: PreviewView = previewView) {
        ensureBound()
        bind(lensFacing, targetView)
    }

    suspend fun releaseCamera() {
        withContext(Dispatchers.Main) {
            provider?.unbindAll()
            videoCapture = null
            camera = null
        }
    }

    suspend fun startRecording(file: File, withAudio: Boolean): RecordingHandle {
        ensureBound()
        val capture = checkNotNull(videoCapture) { "Camera is not bound" }
        file.parentFile?.mkdirs()
        if (file.exists()) file.delete()

        val deferred = CompletableDeferred<RecordingResult>()
        val startedAtMs = android.os.SystemClock.elapsedRealtime()
        val pending = capture.output
            .prepareRecording(context, FileOutputOptions.Builder(file).build())
        val pendingWithAudio = if (withAudio) pending.withAudioEnabled() else pending
        val recording = pendingWithAudio.start(
            ContextCompat.getMainExecutor(context)
        ) { event ->
            if (event is VideoRecordEvent.Finalize) {
                val errorCode = event.error
                val error = if (errorCode != 0) {
                    IllegalStateException("Recording failed with error code $errorCode")
                } else {
                    null
                }
                deferred.complete(
                    RecordingResult(
                        file = file,
                        durationMs = android.os.SystemClock.elapsedRealtime() - startedAtMs,
                        error = error
                    )
                )
            }
        }
        return RecordingHandle(recording, deferred)
    }
}
