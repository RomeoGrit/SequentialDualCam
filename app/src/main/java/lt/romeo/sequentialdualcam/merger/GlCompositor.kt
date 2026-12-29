package lt.romeo.sequentialdualcam.merger

import android.opengl.GLES11Ext
import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * Draws two external-OES camera textures into normalized rects of one canvas.
 * Rects are [left, top, width, height] fractions of the output, top-left origin.
 * Each texture is centre-cropped (aspect-cover, never stretched), optionally
 * rotated by the clip's metadata rotation and mirrored, then clipped to a
 * rounded-rect SDF of the given corner radius.
 */
class GlCompositor {
    private var program = 0
    private var posAttr = 0
    private var uvAttr = 0
    private var texUniform = 0
    private var mirrorUniform = 0
    private var rotUniform = 0
    private var srcAspectUniform = 0
    private var dstSizeUniform = 0
    private var radiusUniform = 0
    private var diagUniform = 0
    private var diagEnabledUniform = 0
    private var diagGapUniform = 0
    private var solidUniform = 0

    private val positions: FloatBuffer = makeFloatBuffer(RECT_MAX * 4 * 2)
    private val uvs: FloatBuffer = makeFloatBuffer(RECT_MAX * 4 * 2)

    init {
        program = createProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        posAttr = GLES20.glGetAttribLocation(program, "aPosition")
        uvAttr = GLES20.glGetAttribLocation(program, "aUv")
        texUniform = GLES20.glGetUniformLocation(program, "uTex")
        mirrorUniform = GLES20.glGetUniformLocation(program, "uMirror")
        rotUniform = GLES20.glGetUniformLocation(program, "uRotDeg")
        srcAspectUniform = GLES20.glGetUniformLocation(program, "uSrcAspect")
        dstSizeUniform = GLES20.glGetUniformLocation(program, "uDstSizePx")
        radiusUniform = GLES20.glGetUniformLocation(program, "uRadiusPx")
        diagUniform = GLES20.glGetUniformLocation(program, "uDiag")
        diagEnabledUniform = GLES20.glGetUniformLocation(program, "uDiagEnabled")
        diagGapUniform = GLES20.glGetUniformLocation(program, "uDiagGap")
        solidUniform = GLES20.glGetUniformLocation(program, "uSolid")
    }

    fun createOesTexture(): Int {
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textures[0])
        GLES20.glTexParameterf(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_MIN_FILTER,
            GLES20.GL_LINEAR.toFloat()
        )
        GLES20.glTexParameterf(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_MAG_FILTER,
            GLES20.GL_LINEAR.toFloat()
        )
        GLES20.glTexParameterf(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_WRAP_S,
            GLES20.GL_CLAMP_TO_EDGE.toFloat()
        )
        GLES20.glTexParameterf(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_WRAP_T,
            GLES20.GL_CLAMP_TO_EDGE.toFloat()
        )
        return textures[0]
    }

    fun draw(
        texture: Int,
        srcWidth: Int,
        srcHeight: Int,
        rotationDeg: Int,
        mirror: Boolean,
        rectNorm: FloatArray,
        canvasWidth: Int,
        canvasHeight: Int,
        radiusPx: Float,
        diag: FloatArray? = null,
        diagGap: Float = 0f,
        solid: Boolean = false,
        star: Boolean = false
    ) {
        val left = rectNorm[0]
        val top = rectNorm[1]
        val width = rectNorm[2]
        val height = rectNorm[3]
        if (width <= 0f || height <= 0f) return

        val x0 = left * 2f - 1f
        val x1 = (left + width) * 2f - 1f
        val yTop = 1f - top * 2f
        val yBottom = 1f - (top + height) * 2f

        val vertexCount: Int
        if (star) {
            // Decagon star fan (alternating outer/inner radii) inside the
            // bounding rect; texture is sampled by normalized uv.
            positions.clear()
            uvs.clear()
            val minPx = minOf(width * canvasWidth, height * canvasHeight)
            val rx = (minPx / 2f) / (width * canvasWidth)
            val ry = (minPx / 2f) / (height * canvasHeight)
            fun addVert(nx: Float, ny: Float) {
                val u = 0.5f + nx
                val v = 0.5f + ny
                positions.put(
                    floatArrayOf(
                        (left + u * width) * 2f - 1f,
                        1f - (top + (0.5f - ny) * height) * 2f
                    )
                )
                uvs.put(floatArrayOf(u, v))
            }
            addVert(0f, 0f)
            for (i in 0..10) {
                val idx = i % 10
                val ang = (Math.PI / 2.0 + idx * Math.PI / 5.0).toFloat()
                val r = if (idx % 2 == 0) 1f else 0.45f
                addVert(
                    kotlin.math.cos(ang) * rx * r,
                    kotlin.math.sin(ang) * ry * r
                )
            }
            vertexCount = 12
        } else {
            positions.clear()
            positions.put(floatArrayOf(x0, yBottom, x1, yBottom, x0, yTop, x1, yTop))
            uvs.clear()
            uvs.put(floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f))
            vertexCount = 4
        }
        positions.position(0)
        uvs.position(0)

        val swapped = rotationDeg == 90 || rotationDeg == 270
        val effSrcAspect = if (swapped) {
            srcHeight.toFloat() / srcWidth
        } else {
            srcWidth.toFloat() / srcHeight
        }

        GLES20.glUseProgram(program)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texture)
        GLES20.glUniform1i(texUniform, 0)
        GLES20.glUniform1f(mirrorUniform, if (mirror) 1f else 0f)
        GLES20.glUniform1f(rotUniform, rotationDeg.toFloat())
        GLES20.glUniform1f(srcAspectUniform, effSrcAspect)
        GLES20.glUniform2f(
            dstSizeUniform,
            width * canvasWidth,
            height * canvasHeight
        )
        GLES20.glUniform1f(radiusUniform, radiusPx)
        GLES20.glUniform3f(
            diagUniform,
            diag?.get(0) ?: 0f,
            diag?.get(1) ?: 0f,
            diag?.get(2) ?: 0f
        )
        GLES20.glUniform1f(diagEnabledUniform, if (diag != null) 1f else 0f)
        GLES20.glUniform1f(diagGapUniform, diagGap)
        GLES20.glUniform1f(solidUniform, if (solid) 1f else 0f)

        GLES20.glEnableVertexAttribArray(posAttr)
        GLES20.glVertexAttribPointer(posAttr, 2, GLES20.GL_FLOAT, false, 0, positions)
        GLES20.glEnableVertexAttribArray(uvAttr)
        GLES20.glVertexAttribPointer(uvAttr, 2, GLES20.GL_FLOAT, false, 0, uvs)
        GLES20.glDrawArrays(
            if (star) GLES20.GL_TRIANGLE_FAN else GLES20.GL_TRIANGLE_STRIP,
            0,
            vertexCount
        )
        GLES20.glDisableVertexAttribArray(posAttr)
        GLES20.glDisableVertexAttribArray(uvAttr)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, 0)
    }

    fun release() {
        if (program != 0) {
            GLES20.glDeleteProgram(program)
            program = 0
        }
    }

    private fun makeFloatBuffer(capacity: Int): FloatBuffer =
        ByteBuffer.allocateDirect(capacity * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()

    private fun createProgram(vertexSource: String, fragmentSource: String): Int {
        val vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, vertexSource)
        val fragmentShader = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource)
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vertexShader)
        GLES20.glAttachShader(prog, fragmentShader)
        GLES20.glLinkProgram(prog)
        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, linkStatus, 0)
        check(linkStatus[0] != 0) {
            "Program link failed: ${GLES20.glGetProgramInfoLog(prog)}"
        }
        GLES20.glDeleteShader(vertexShader)
        GLES20.glDeleteShader(fragmentShader)
        return prog
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val compileStatus = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compileStatus, 0)
        check(compileStatus[0] != 0) {
            "Shader compile failed: ${GLES20.glGetShaderInfoLog(shader)}"
        }
        return shader
    }

    companion object {
        private const val RECT_MAX = 4

        private const val VERTEX_SHADER = """
            attribute vec4 aPosition;
            attribute vec2 aUv;
            varying vec2 vUv;
            void main() {
                gl_Position = aPosition;
                vUv = aUv;
            }
        """

        private const val FRAGMENT_SHADER = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            varying vec2 vUv;
            uniform samplerExternalOES uTex;
            uniform float uMirror;
            uniform float uRotDeg;
            uniform float uSrcAspect;
            uniform vec2 uDstSizePx;
            uniform float uRadiusPx;
            uniform vec3 uDiag;
            uniform float uDiagEnabled;
            uniform float uDiagGap;
            uniform float uSolid;
            void main() {
                vec2 p = (vUv - 0.5) * uDstSizePx;
                vec2 halfSize = uDstSizePx * 0.5;
                float r = min(uRadiusPx, min(halfSize.x, halfSize.y));
                if (r > 0.5) {
                    vec2 q = abs(p) - (halfSize - r);
                    float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
                    if (d > 0.0) discard;
                }
                if (uDiagEnabled > 0.5) {
                    float dl = uDiag.x * vUv.x + uDiag.y * vUv.y + uDiag.z;
                    if (uSolid > 0.5) {
                        if (abs(dl) > uDiagGap) discard;
                        gl_FragColor = vec4(0.0, 0.0, 0.0, 1.0);
                        return;
                    }
                    if (dl > 0.0) discard;
                }
                vec2 duv = vUv;
                if (uMirror > 0.5) duv.x = 1.0 - duv.x;
                float dstAspect = uDstSizePx.x / uDstSizePx.y;
                if (uSrcAspect > dstAspect) {
                    duv.x = (duv.x - 0.5) * (dstAspect / uSrcAspect) + 0.5;
                } else {
                    duv.y = (duv.y - 0.5) * (uSrcAspect / dstAspect) + 0.5;
                }
                float ang = radians(uRotDeg);
                float ca = cos(ang);
                float sa = sin(ang);
                vec2 c = duv - 0.5;
                vec2 suv = vec2(c.x * ca - c.y * sa, c.x * sa + c.y * ca) + 0.5;
                // OES texture space is y-flipped vs GL uv, which turns the
                // rotation above into a mirrored image; flip y back.
                suv.y = 1.0 - suv.y;
                gl_FragColor = texture2D(uTex, suv);
            }
        """
    }
}
