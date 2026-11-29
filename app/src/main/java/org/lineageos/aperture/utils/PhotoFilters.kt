package org.lineageos.aperture.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ColorMatrix
import androidx.preference.PreferenceManager
import org.lineageos.aperture.R
import kotlin.math.floor
import kotlin.math.sqrt

/**
 * Colour filters and art effects. Basic filters are colour matrices; art effects are
 * AGSL shaders for the live preview (Android 13+) with matching CPU versions for saved photos.
 */
object PhotoFilters {
    const val KEY = "photo_filter"

    data class Filter(val id: String, val label: Int)

    val all = listOf(
        Filter("none", R.string.filter_none),
        Filter("vivid", R.string.filter_vivid),
        Filter("warm", R.string.filter_warm),
        Filter("cool", R.string.filter_cool),
        Filter("mono", R.string.filter_mono),
        Filter("film", R.string.filter_film),
        Filter("duotone", R.string.filter_duotone),
        Filter("posterise", R.string.filter_posterise),
        Filter("popart", R.string.filter_popart),
        Filter("neon", R.string.filter_neon),
        Filter("sketch", R.string.filter_sketch),
    )

    private val ART = setOf("duotone", "posterise", "popart", "neon", "sketch")

    fun current(context: Context) =
        PreferenceManager.getDefaultSharedPreferences(context).getString(KEY, "none") ?: "none"

    fun isArt(id: String) = id in ART

    // ---------- basic colour filters ----------

    fun matrix(id: String): ColorMatrix? = when (id) {
        "vivid" -> ColorMatrix().apply { setSaturation(1.45f); postConcat(contrast(1.08f)) }
        "warm" -> ColorMatrix(floatArrayOf(
            1.08f, 0f, 0f, 0f, 8f,
            0f, 1.02f, 0f, 0f, 0f,
            0f, 0f, 0.88f, 0f, -6f,
            0f, 0f, 0f, 1f, 0f,
        ))
        "cool" -> ColorMatrix(floatArrayOf(
            0.92f, 0f, 0f, 0f, -4f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1.1f, 0f, 10f,
            0f, 0f, 0f, 1f, 0f,
        ))
        "mono" -> ColorMatrix().apply { setSaturation(0f); postConcat(contrast(1.1f)) }
        "film" -> ColorMatrix().apply {
            setSaturation(0.75f)
            postConcat(ColorMatrix(floatArrayOf(
                0.9f, 0f, 0f, 0f, 22f,
                0f, 0.88f, 0f, 0f, 16f,
                0f, 0f, 0.8f, 0f, 10f,
                0f, 0f, 0f, 1f, 0f,
            )))
        }
        else -> null
    }

    private fun contrast(c: Float): ColorMatrix {
        val t = 128f * (1f - c)
        return ColorMatrix(floatArrayOf(
            c, 0f, 0f, 0f, t,
            0f, c, 0f, 0f, t,
            0f, 0f, c, 0f, t,
            0f, 0f, 0f, 1f, 0f,
        ))
    }

    // ---------- art effects: live preview shaders (AGSL) ----------

    private const val EDGES = """
        uniform shader content;
        float lum(float2 q) { return dot(float3(content.eval(q).rgb), float3(0.299, 0.587, 0.114)); }
        float edge(float2 p) {
            float d = 2.0;
            float tl = lum(p + float2(-d, -d)); float l = lum(p + float2(-d, 0.0)); float bl = lum(p + float2(-d, d));
            float tr = lum(p + float2(d, -d));  float r = lum(p + float2(d, 0.0));  float br = lum(p + float2(d, d));
            float t = lum(p + float2(0.0, -d)); float b = lum(p + float2(0.0, d));
            float gx = -tl - 2.0 * l - bl + tr + 2.0 * r + br;
            float gy = -tl - 2.0 * t - tr + bl + 2.0 * b + br;
            return clamp(length(float2(gx, gy)) * 2.0, 0.0, 1.0);
        }
    """

    fun shader(id: String): String? = when (id) {
        "duotone" -> """
            uniform shader content;
            half4 main(float2 p) {
                half4 c = content.eval(p);
                half l = dot(c.rgb, half3(0.299, 0.587, 0.114));
                return half4(mix(half3(0.10, 0.05, 0.35), half3(1.0, 0.55, 0.75), l), 1.0);
            }
        """
        "posterise" -> """
            uniform shader content;
            half4 main(float2 p) {
                half4 c = content.eval(p);
                return half4(clamp(floor(c.rgb * 4.0) / 3.0, 0.0, 1.0), 1.0);
            }
        """
        "popart" -> """
            uniform shader content;
            half4 main(float2 p) {
                half4 c = content.eval(p);
                half l = dot(c.rgb, half3(0.299, 0.587, 0.114));
                half3 s = clamp(mix(half3(l), c.rgb, 2.0), 0.0, 1.0);
                return half4(clamp(floor(s * 3.0) / 2.0, 0.0, 1.0), 1.0);
            }
        """
        "neon" -> EDGES + """
            half4 main(float2 p) {
                half3 col = content.eval(p).rgb;
                half3 g = normalize(col + 0.05) * 1.6;
                return half4(clamp(g * half(edge(p)), 0.0, 1.0), 1.0);
            }
        """
        "sketch" -> EDGES + """
            half4 main(float2 p) {
                half v = half(1.0 - clamp(edge(p) * 1.5, 0.0, 1.0)) * 0.96 + 0.04;
                return half4(v, v, v, 1.0);
            }
        """
        else -> null
    }

    // ---------- art effects: saved photos (CPU, same maths as the shaders) ----------

    fun applyArt(id: String, input: Bitmap): Bitmap {
        val src = downscale(input, 3000)
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        src.recycle()

        when (id) {
            "duotone" -> for (i in px.indices) {
                val l = lum(px[i]) / 255f
                px[i] = rgb(lerp(26f, 255f, l), lerp(13f, 140f, l), lerp(90f, 191f, l))
            }

            "posterise" -> for (i in px.indices) {
                val c = px[i]
                px[i] = rgb(
                    q(Color.red(c).toFloat(), 4), q(Color.green(c).toFloat(), 4), q(Color.blue(c).toFloat(), 4)
                )
            }

            "popart" -> for (i in px.indices) {
                val c = px[i]
                val l = lum(c)
                px[i] = rgb(
                    q((l + (Color.red(c) - l) * 2f).coerceIn(0f, 255f), 3),
                    q((l + (Color.green(c) - l) * 2f).coerceIn(0f, 255f), 3),
                    q((l + (Color.blue(c) - l) * 2f).coerceIn(0f, 255f), 3),
                )
            }

            "neon", "sketch" -> {
                val lu = IntArray(w * h) { lum(px[it]).toInt() }
                val d = maxOf(2, w / 540)
                val out = IntArray(w * h)
                for (y in 0 until h) {
                    val ym = maxOf(y - d, 0) * w
                    val y0 = y * w
                    val yp = minOf(y + d, h - 1) * w
                    for (x in 0 until w) {
                        val xm = maxOf(x - d, 0)
                        val xp = minOf(x + d, w - 1)
                        val gx = -lu[ym + xm] - 2 * lu[y0 + xm] - lu[yp + xm] +
                                lu[ym + xp] + 2 * lu[y0 + xp] + lu[yp + xp]
                        val gy = -lu[ym + xm] - 2 * lu[ym + x] - lu[ym + xp] +
                                lu[yp + xm] + 2 * lu[yp + x] + lu[yp + xp]
                        val e = (sqrt((gx * gx + gy * gy).toFloat()) / 255f * 2f).coerceIn(0f, 1f)
                        out[y0 + x] = if (id == "neon") {
                            val c = px[y0 + x]
                            val r = Color.red(c) + 13f
                            val g = Color.green(c) + 13f
                            val b = Color.blue(c) + 13f
                            val n = sqrt(r * r + g * g + b * b).coerceAtLeast(1f)
                            val k = 255f * 1.6f * e / n
                            rgb(r * k, g * k, b * k)
                        } else {
                            val v = (1f - (e * 1.5f).coerceIn(0f, 1f)) * 245f + 10f
                            rgb(v, v, v)
                        }
                    }
                }
                System.arraycopy(out, 0, px, 0, px.size)
            }
        }

        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(px, 0, w, 0, 0, w, h)
        }
    }

    private fun downscale(b: Bitmap, maxSide: Int): Bitmap {
        val scale = maxSide.toFloat() / maxOf(b.width, b.height)
        if (scale >= 1f) return b
        return Bitmap.createScaledBitmap(b, (b.width * scale).toInt(), (b.height * scale).toInt(), true)
            .also { if (it !== b) b.recycle() }
    }

    private fun lum(c: Int) = 0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)
    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
    private fun q(v: Float, levels: Int) = (floor(v * levels / 256f) * 255f / (levels - 1)).coerceIn(0f, 255f)
    private fun rgb(r: Float, g: Float, b: Float) = Color.rgb(
        r.toInt().coerceIn(0, 255), g.toInt().coerceIn(0, 255), b.toInt().coerceIn(0, 255)
    )
}
