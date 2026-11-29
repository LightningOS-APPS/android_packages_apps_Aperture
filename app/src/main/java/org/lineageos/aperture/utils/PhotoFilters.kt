package org.lineageos.aperture.utils

import android.content.Context
import android.graphics.ColorMatrix
import androidx.preference.PreferenceManager
import org.lineageos.aperture.R

/** Colour filters, shown live in the preview and baked into saved photos. */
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
    )

    fun current(context: Context) =
        PreferenceManager.getDefaultSharedPreferences(context).getString(KEY, "none") ?: "none"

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
}
