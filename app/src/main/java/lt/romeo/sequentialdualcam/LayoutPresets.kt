package lt.romeo.sequentialdualcam

/**
 * Layout presets. Each preset is expressed as a "main" rect and a "small"
 * rect issued to the other camera; diagonal presets instead use full-frame
 * rects clipped by a diagonal half-plane. [primaryFront] picks which clip
 * gets the main side.
 *
 * Rects are [left, top, width, height] fractions of the 720x1280 canvas.
 * Diagonals are [A, B, C] in shader uv coords (x right, y up, 0..1):
 * a quad is discarded where A*x + B*y + C > 0.
 */
enum class LayoutKind(val labelLt: String) {
    INSET("Įdėtinis"),
    BUBBLE("Burbuliukas"),
    SQUARE_WINDOW("Kvadratas"),
    INSET_TOP("Mažas virš."),
    BUBBLE_CENTER("Burb. vidury"),
    SQUARE_CENTER("Kvad. vidury"),
    TOP_BOTTOM("Per pusę"),
    SQUARE_ON_TOP("Kvad. viršuje"),
    SQUARE_BOTTOM("Kvad. apačioj"),
    TWO_THIRDS("2/3 viršuje"),
    THIRD_TOP("1/3 viršuje"),
    SIDE_BY_SIDE("Šalia"),
    THIRD_LEFT("1/3 kairėje"),
    THIRD_RIGHT("1/3 dešinėje"),
    DIAGONAL_TL("Įstriža \\"),
    DIAGONAL_TR("Įstriža /"),
    DIAGONAL_STEEP("Staigi \\"),
    DIAGONAL_SHALLOW("Lėkšta \\"),
    STRIP_BOTTOM("Juosta apat."),
    STRIP_TOP("Juosta virš.")
}

class LayoutSpec(
    /** Rect for the back-camera clip. */
    val backRect: FloatArray,
    val frontRect: FloatArray,
    val backRadiusPx: Float,
    val frontRadiusPx: Float,
    val backDiag: FloatArray? = null,
    val frontDiag: FloatArray? = null,
    val diagGapPx: Float = 0f
)

object Layouts {
    fun spec(
        kind: LayoutKind,
        primaryFront: Boolean,
        canvasWidth: Int = 720,
        canvasHeight: Int = 1280
    ): LayoutSpec {
        val full = floatArrayOf(0f, 0f, 1f, 1f)
        val canvasAspect = canvasWidth.toFloat() / canvasHeight

        var mainRect = full
        var smallRect = full
        var smallRadiusPx = 0f
        var mainDiag: FloatArray? = null
        var smallDiag: FloatArray? = null
        var diagGapPx = 0f

        when (kind) {
            LayoutKind.INSET -> {
                val w = 0.40f
                val h = 0.30f
                val margin = 0.04f
                smallRect = floatArrayOf(1f - margin - w, 1f - margin - h, w, h)
                smallRadiusPx = 28f
            }
            LayoutKind.BUBBLE -> {
                val w = 0.38f
                val h = w * canvasAspect
                val margin = 0.05f
                smallRect = floatArrayOf(1f - margin - w, 1f - margin - h, w, h)
                smallRadiusPx = minOf(w * canvasWidth, h * canvasHeight) / 2f
            }
            LayoutKind.SQUARE_WINDOW -> {
                val w = 0.46f
                val h = w * canvasAspect
                val margin = 0.05f
                smallRect = floatArrayOf(1f - margin - w, 1f - margin - h, w, h)
                smallRadiusPx = 20f
            }
            LayoutKind.INSET_TOP -> {
                val w = 0.40f
                val h = 0.30f
                val margin = 0.04f
                smallRect = floatArrayOf(1f - margin - w, margin, w, h)
                smallRadiusPx = 28f
            }
            LayoutKind.BUBBLE_CENTER -> {
                val w = 0.52f
                val h = w * canvasAspect
                smallRect = floatArrayOf((1f - w) / 2f, (1f - h) / 2f, w, h)
                smallRadiusPx = minOf(w * canvasWidth, h * canvasHeight) / 2f
            }
            LayoutKind.SQUARE_CENTER -> {
                val w = 0.44f
                val h = w * canvasAspect
                smallRect = floatArrayOf((1f - w) / 2f, (1f - h) / 2f, w, h)
                smallRadiusPx = 20f
            }
            LayoutKind.TOP_BOTTOM -> {
                mainRect = floatArrayOf(0f, 0f, 1f, 0.5f)
                smallRect = floatArrayOf(0f, 0.5f, 1f, 0.5f)
            }
            LayoutKind.SQUARE_ON_TOP -> {
                val topH = canvasAspect
                smallRect = floatArrayOf(0f, 0f, 1f, topH)
                mainRect = floatArrayOf(0f, topH, 1f, 1f - topH)
            }
            LayoutKind.SQUARE_BOTTOM -> {
                val bottomH = canvasAspect
                mainRect = floatArrayOf(0f, 0f, 1f, 1f - bottomH)
                smallRect = floatArrayOf(0f, 1f - bottomH, 1f, bottomH)
            }
            LayoutKind.TWO_THIRDS -> {
                mainRect = floatArrayOf(0f, 0f, 1f, 2f / 3f)
                smallRect = floatArrayOf(0f, 2f / 3f, 1f, 1f / 3f)
            }
            LayoutKind.THIRD_TOP -> {
                smallRect = floatArrayOf(0f, 0f, 1f, 1f / 3f)
                mainRect = floatArrayOf(0f, 1f / 3f, 1f, 2f / 3f)
            }
            LayoutKind.SIDE_BY_SIDE -> {
                mainRect = floatArrayOf(0f, 0f, 0.5f, 1f)
                smallRect = floatArrayOf(0.5f, 0f, 0.5f, 1f)
            }
            LayoutKind.THIRD_LEFT -> {
                smallRect = floatArrayOf(0f, 0f, 1f / 3f, 1f)
                mainRect = floatArrayOf(1f / 3f, 0f, 2f / 3f, 1f)
            }
            LayoutKind.THIRD_RIGHT -> {
                mainRect = floatArrayOf(0f, 0f, 2f / 3f, 1f)
                smallRect = floatArrayOf(2f / 3f, 0f, 1f / 3f, 1f)
            }
            LayoutKind.DIAGONAL_TL -> {
                // Line from top-left to bottom-right; main below-left.
                mainDiag = floatArrayOf(1f, 1f, -1f)
                smallDiag = floatArrayOf(-1f, -1f, 1f)
                diagGapPx = 10f
            }
            LayoutKind.DIAGONAL_TR -> {
                // Line from bottom-left to top-right; main above.
                mainDiag = floatArrayOf(1f, -1f, 0f)
                smallDiag = floatArrayOf(-1f, 1f, 0f)
                diagGapPx = 10f
            }
            LayoutKind.DIAGONAL_STEEP -> {
                // Steep line through (0,1)-(0.35,0); small left triangle.
                mainDiag = floatArrayOf(-1f, -0.35f, 0.35f)
                smallDiag = floatArrayOf(1f, 0.35f, -0.35f)
                diagGapPx = 10f
            }
            LayoutKind.DIAGONAL_SHALLOW -> {
                // Shallow line through (0,0.65)-(1,0); small bottom-left.
                mainDiag = floatArrayOf(-0.65f, -1f, 0.65f)
                smallDiag = floatArrayOf(0.65f, 1f, -0.65f)
                diagGapPx = 10f
            }
            LayoutKind.STRIP_BOTTOM -> {
                smallRect = floatArrayOf(0f, 0.8f, 1f, 0.2f)
                smallRadiusPx = 12f
            }
            LayoutKind.STRIP_TOP -> {
                smallRect = floatArrayOf(0f, 0f, 1f, 0.2f)
                smallRadiusPx = 12f
            }
        }

        return if (primaryFront) {
            LayoutSpec(
                backRect = smallRect,
                frontRect = mainRect,
                backRadiusPx = smallRadiusPx,
                frontRadiusPx = 0f,
                backDiag = smallDiag,
                frontDiag = mainDiag,
                diagGapPx = diagGapPx
            )
        } else {
            LayoutSpec(
                backRect = mainRect,
                frontRect = smallRect,
                backRadiusPx = 0f,
                frontRadiusPx = smallRadiusPx,
                backDiag = mainDiag,
                frontDiag = smallDiag,
                diagGapPx = diagGapPx
            )
        }
    }
}
