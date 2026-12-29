package lt.romeo.sequentialdualcam

enum class MusicLevel(val labelLt: String, val gain: Float, val bars: Int) {
    FULL("Pilna", 0.35f, 3),
    SOFT("Subtili", 0.25f, 2),
    LOW("Pritildyta", 0.14f, 1)
}
