package lt.romeo.sequentialdualcam

enum class MusicLevel(
    val labelLt: String,
    val gain: Float,
    val bars: Int,
    val previewGain: Float
) {
    FULL("Pilna", 0.35f, 3, 1.0f),
    SOFT("Subtili", 0.25f, 2, 0.7f),
    LOW("Pritildyta", 0.14f, 1, 0.45f)
}
