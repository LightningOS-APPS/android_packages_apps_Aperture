package org.lineageos.aperture.ui

import android.app.Activity
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.pm.PackageInfoCompat
import androidx.preference.PreferenceManager
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.lineageos.aperture.R

/** "What's new" dialog: shown once per version, and from Settings. */
object Changelog {
    private const val PREF_SEEN = "expressive_changelog_seen_version"

    fun maybeShow(activity: Activity) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val version = try {
            PackageInfoCompat.getLongVersionCode(
                activity.packageManager.getPackageInfo(activity.packageName, 0)
            )
        } catch (e: Exception) {
            return
        }
        if (prefs.getLong(PREF_SEEN, -1L) == version) return
        prefs.edit().putLong(PREF_SEEN, version).apply()
        activity.window.decorView.postDelayed({
            if (!activity.isFinishing && !activity.isDestroyed) show(activity)
        }, 600)
    }

    fun show(context: Context) {
        val d = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val primary = MaterialColors.getColor(context, androidx.appcompat.R.attr.colorPrimary, 0xFFADC6FF.toInt())
        val onSurface = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnSurface, 0xFFE2E2E9.toInt())
        val muted = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFFC4C6D0.toInt())

        val list = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(4), dp(24), dp(8))
        }
        list.addView(TextView(context).apply {
            setText(R.string.changelog_subtitle)
            setTextColor(muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        })
        val sections = listOf(
            R.string.changelog_look to R.array.changelog_look_items,
            R.string.changelog_capture to R.array.changelog_capture_items,
            R.string.changelog_effects to R.array.changelog_effects_items,
            R.string.changelog_extras to R.array.changelog_extras_items,
        )
        for ((title, items) in sections) {
            list.addView(TextView(context).apply {
                setText(title)
                setTextColor(primary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setTypeface(typeface, Typeface.BOLD)
                setPadding(0, dp(18), 0, dp(6))
            })
            for (item in context.resources.getStringArray(items)) {
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, dp(4), 0, dp(4))
                }
                row.addView(View(context).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(primary)
                    }
                }, LinearLayout.LayoutParams(dp(6), dp(6)).apply {
                    topMargin = dp(8)
                    marginEnd = dp(12)
                })
                row.addView(TextView(context).apply {
                    text = item
                    setTextColor(onSurface)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    setLineSpacing(0f, 1.15f)
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                list.addView(row)
            }
        }
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.changelog_title)
            .setView(ScrollView(context).apply { addView(list) })
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }
}
