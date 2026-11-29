package org.lineageos.aperture.ui

import android.animation.ValueAnimator
import android.content.Context
import android.util.AttributeSet
import android.view.View
import androidx.appcompat.widget.AppCompatImageButton
import org.lineageos.aperture.R

/** Floating button that hides the camera controls, leaving the shutter over the full-screen preview. */
class ControlsToggleButton @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : AppCompatImageButton(context, attrs) {

    private var hidden = false

    init {
        setOnClickListener { toggle() }
    }


    private fun toggle() {
        val root = rootView
        hidden = !hidden
        listOf(
            R.id.topControlsPill, R.id.secondaryBottomBarLayout, R.id.cameraModeSelectorLayout,
            R.id.galleryButtonCardView, R.id.flipCameraButton
        ).mapNotNull { root.findViewById<View>(it) }.forEach { v ->
            if (hidden) {
                v.animate().alpha(0f).setDuration(160).withEndAction {
                    v.scaleX = 0f; v.scaleY = 0f   // can't be tapped while hidden
                }.start()
            } else {
                v.scaleX = 1f; v.scaleY = 1f
                v.animate().alpha(1f).setDuration(200).start()
            }
        }
        root.findViewById<View>(R.id.primaryBarLayout)?.background?.mutate()?.let { d ->
            ValueAnimator.ofInt(d.alpha, if (hidden) 0 else 255).apply {
                duration = 200
                addUpdateListener { d.alpha = it.animatedValue as Int }
            }.start()
        }
        if (hidden) root.findViewById<View>(R.id.secondaryTopBarLayout)?.visibility = View.GONE
        animate().rotation(if (hidden) 180f else 0f).setDuration(200).start()
        contentDescription = if (hidden) "Show controls" else "Hide controls"
    }
}
