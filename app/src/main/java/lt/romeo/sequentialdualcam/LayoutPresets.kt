package lt.romeo.sequentialdualcam

/**
 * Two-step layout presets: first pick a category (shape or split direction),
 * then a sub-template. Each preset is expressed as a "main" rect and a
 * "small" rect issued to the other camera; [primaryFront] picks which clip
 * gets the main side. Shape categories place a shaped window (circle,
 * rounded rect, square, star) at a corner or the centre over the full frame.
 *
 * Rects are [left, top, width, height] fractions of the 720x1280 canvas.
 */
enum class TemplateCategory(val labelLt: String) {
    CIRCLE("Apskritimas"),
    RECT("Stačiakampis"),
    SQUARE("Kvadratas"),
    STAR("Žvaigždė"),
    HORIZONTAL("Horizontalus"),
    VERTICAL("Vertikalus")
}

enum class ShapePos {
    TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, CENTER
}

enum class ClipShape {
    RECT, CIRCLE, ROUNDED, SQUARE, STAR
}

enum class LayoutKind(
    val labelLt: String,
    val category: TemplateCategory,
    val shapePos: ShapePos? = null,
    val topFraction: Float = 0.5f,
    val leftFraction: Float = 0.5f
) {
    // Circle windows (5)
    CIRCLE_TL("Kair. virš.", TemplateCategory.CIRCLE, ShapePos.TOP_LEFT),
    CIRCLE_TR("Deš. virš.", TemplateCategory.CIRCLE, ShapePos.TOP_RIGHT),
    CIRCLE_BL("Kair. apač.", TemplateCategory.CIRCLE, ShapePos.BOTTOM_LEFT),
    CIRCLE_BR("Deš. apač.", TemplateCategory.CIRCLE, ShapePos.BOTTOM_RIGHT),
    CIRCLE_CENTER("Centre", TemplateCategory.CIRCLE, ShapePos.CENTER),

    // Rounded-rectangle windows (5)
    RECT_TL("Kair. virš.", TemplateCategory.RECT, ShapePos.TOP_LEFT),
    RECT_TR("Deš. virš.", TemplateCategory.RECT, ShapePos.TOP_RIGHT),
    RECT_BL("Kair. apač.", TemplateCategory.RECT, ShapePos.BOTTOM_LEFT),
    RECT_BR("Deš. apač.", TemplateCategory.RECT, ShapePos.BOTTOM_RIGHT),
    RECT_CENTER("Centre", TemplateCategory.RECT, ShapePos.CENTER),

    // Square windows (5)
    SQUARE_TL("Kair. virš.", TemplateCategory.SQUARE, ShapePos.TOP_LEFT),
    SQUARE_TR("Deš. virš.", TemplateCategory.SQUARE, ShapePos.TOP_RIGHT),
    SQUARE_BL("Kair. apač.", TemplateCategory.SQUARE, ShapePos.BOTTOM_LEFT),
    SQUARE_BR("Deš. apač.", TemplateCategory.SQUARE, ShapePos.BOTTOM_RIGHT),
    SQUARE_CENTER("Centre", TemplateCategory.SQUARE, ShapePos.CENTER),

    // Star windows (5)
    STAR_TL("Kair. virš.", TemplateCategory.STAR, ShapePos.TOP_LEFT),
    STAR_TR("Deš. virš.", TemplateCategory.STAR, ShapePos.TOP_RIGHT),
    STAR_BL("Kair. apač.", TemplateCategory.STAR, ShapePos.BOTTOM_LEFT),
    STAR_BR("Deš. apač.", TemplateCategory.STAR, ShapePos.BOTTOM_RIGHT),
    STAR_CENTER("Centre", TemplateCategory.STAR, ShapePos.CENTER),

    // Horizontal splits: top fraction (7)
    H_20("20/80", TemplateCategory.HORIZONTAL, topFraction = 0.2f),
    H_25("25/75", TemplateCategory.HORIZONTAL, topFraction = 0.25f),
    H_33("33/67", TemplateCategory.HORIZONTAL, topFraction = 1f / 3f),
    H_50("50/50", TemplateCategory.HORIZONTAL, topFraction = 0.5f),
    H_67("67/33", TemplateCategory.HORIZONTAL, topFraction = 2f / 3f),
    H_75("75/25", TemplateCategory.HORIZONTAL, topFraction = 0.75f),
    H_80("80/20", TemplateCategory.HORIZONTAL, topFraction = 0.8f),

    // Vertical splits: left fraction (5)
    V_25("25/75", TemplateCategory.VERTICAL, leftFraction = 0.25f),
    V_33("33/67", TemplateCategory.VERTICAL, leftFraction = 1f / 3f),
    V_50("50/50", TemplateCategory.VERTICAL, leftFraction = 0.5f),
    V_67("67/33", TemplateCategory.VERTICAL, leftFraction = 2f / 3f),
    V_75("75/25", TemplateCategory.VERTICAL, leftFraction = 0.75f)
}

class LayoutSpec(
    /** Rect for the back-camera clip. */
    val backRect: FloatArray,
    val frontRect: FloatArray,
    val backRadiusPx: Float,
    val frontRadiusPx: Float,
    val backDiag: FloatArray? = null,
    val frontDiag: FloatArray? = null,
    val diagGapPx: Float = 0f,
    val backShape: ClipShape = ClipShape.RECT,
    val frontShape: ClipShape = ClipShape.RECT
)

object Layouts {
    fun defaultKind(category: TemplateCategory): LayoutKind = when (category) {
        TemplateCategory.CIRCLE -> LayoutKind.CIRCLE_BR
        TemplateCategory.RECT -> LayoutKind.RECT_BR
        TemplateCategory.SQUARE -> LayoutKind.SQUARE_BR
        TemplateCategory.STAR -> LayoutKind.STAR_BR
        TemplateCategory.HORIZONTAL -> LayoutKind.H_50
        TemplateCategory.VERTICAL -> LayoutKind.V_50
    }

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
        var smallShape = ClipShape.RECT

        when (kind.category) {
            TemplateCategory.CIRCLE,
            TemplateCategory.RECT,
            TemplateCategory.SQUARE,
            TemplateCategory.STAR -> {
                val isCenter = kind.shapePos == ShapePos.CENTER
                val (w, h) = when (kind.category) {
                    TemplateCategory.CIRCLE,
                    TemplateCategory.SQUARE -> {
                        val sw = if (isCenter) 0.54f else 0.46f
                        sw to sw * canvasAspect
                    }
                    TemplateCategory.STAR -> {
                        val sw = if (isCenter) 0.56f else 0.48f
                        sw to sw * canvasAspect
                    }
                    else -> {
                        // Portrait 2:3 rectangle (width:height in pixels).
                        if (isCenter) 0.48f to 0.405f else 0.42f to 0.355f
                    }
                }
                val marginX = 0.05f
                val marginY = 0.04f
                val left = when (kind.shapePos) {
                    ShapePos.TOP_LEFT, ShapePos.BOTTOM_LEFT -> marginX
                    ShapePos.TOP_RIGHT, ShapePos.BOTTOM_RIGHT -> 1f - marginX - w
                    else -> (1f - w) / 2f
                }
                val top = when (kind.shapePos) {
                    ShapePos.TOP_LEFT, ShapePos.TOP_RIGHT -> marginY
                    ShapePos.BOTTOM_LEFT, ShapePos.BOTTOM_RIGHT -> 1f - marginY - h
                    else -> (1f - h) / 2f
                }
                smallRect = floatArrayOf(left, top, w, h)
                smallRadiusPx = when (kind.category) {
                    TemplateCategory.CIRCLE ->
                        minOf(w * canvasWidth, h * canvasHeight) / 2f
                    TemplateCategory.SQUARE -> 16f
                    TemplateCategory.STAR -> 0f
                    else -> 28f
                }
                smallShape = when (kind.category) {
                    TemplateCategory.CIRCLE -> ClipShape.CIRCLE
                    TemplateCategory.SQUARE -> ClipShape.SQUARE
                    TemplateCategory.STAR -> ClipShape.STAR
                    else -> ClipShape.ROUNDED
                }
            }
            TemplateCategory.HORIZONTAL -> {
                val tf = kind.topFraction
                mainRect = floatArrayOf(0f, 0f, 1f, tf)
                smallRect = floatArrayOf(0f, tf, 1f, 1f - tf)
            }
            TemplateCategory.VERTICAL -> {
                val lf = kind.leftFraction
                mainRect = floatArrayOf(0f, 0f, lf, 1f)
                smallRect = floatArrayOf(lf, 0f, 1f - lf, 1f)
            }
        }

        return if (primaryFront) {
            LayoutSpec(
                backRect = smallRect,
                frontRect = mainRect,
                backRadiusPx = smallRadiusPx,
                frontRadiusPx = 0f,
                backShape = smallShape,
                frontShape = ClipShape.RECT
            )
        } else {
            LayoutSpec(
                backRect = mainRect,
                frontRect = smallRect,
                backRadiusPx = 0f,
                frontRadiusPx = smallRadiusPx,
                backShape = ClipShape.RECT,
                frontShape = smallShape
            )
        }
    }
}
