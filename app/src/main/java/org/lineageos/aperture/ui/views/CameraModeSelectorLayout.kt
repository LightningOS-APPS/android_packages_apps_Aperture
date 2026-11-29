/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.aperture.ui.views

import android.animation.ValueAnimator
import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.view.doOnLayout
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import com.google.android.material.button.MaterialButton
import org.lineageos.aperture.R
import org.lineageos.aperture.ext.px
import org.lineageos.aperture.models.CameraMode
import org.lineageos.aperture.models.CameraState
import org.lineageos.aperture.utils.TimeUtils
import kotlin.reflect.cast

class CameraModeSelectorLayout @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {
    // Views
    private val cameraModeButtonsLinearLayout by lazy { findViewById<LinearLayout>(R.id.cameraModeButtonsLinearLayout) }
    private val cameraModeHighlightButton by lazy { findViewById<MaterialButton>(R.id.cameraModeHighlightButton) }
    private val videoDurationButton by lazy { findViewById<MaterialButton>(R.id.videoDurationButton) }
    private val cameraModeScroll by lazy { findViewById<android.widget.HorizontalScrollView>(R.id.cameraModeScroll) }

    // System services
    private val layoutInflater by lazy { context.getSystemService(LayoutInflater::class.java) }

    private val cameraToButton = mutableMapOf<CameraMode, MaterialButton>()

    private var inSingleCaptureMode = false
    private var cameraState = CameraState.IDLE
    private var currentCameraMode = CameraMode.PHOTO
    private var highlightTarget: MaterialButton? = null
    private var highlightAnimating = false
    private val extraButtons = mutableListOf<MaterialButton>()
    private val extraSupported = mutableMapOf<MaterialButton, Boolean>()

    /** A photo variant (Night, Portrait) to highlight instead of Photo. */
    var activeExtra: MaterialButton? = null
        set(value) {
            if (field === value) return
            field = value
            setCurrentCameraMode(currentCameraMode)
        }

    fun addExtraMode(text: CharSequence, index: Int, onClick: () -> Unit): MaterialButton =
        MaterialButton::class.cast(
            layoutInflater.inflate(R.layout.camera_mode_button, this, false)
        ).apply {
            this.text = text
            setOnClickListener { onClick() }
        }.also {
            cameraModeButtonsLinearLayout.addView(it, index)
            extraButtons.add(it)
            updateButtons()
        }

    fun setExtraSupported(button: MaterialButton, supported: Boolean) {
        if (extraSupported[button] == supported) return
        extraSupported[button] = supported
        updateButtons()
        setCurrentCameraMode(currentCameraMode)
    }

    var onModeSelectedCallback: (cameraMode: CameraMode) -> Unit = {}

    init {
        inflate(context, R.layout.camera_mode_selector_layout, this)

        for (cameraMode in CameraMode.entries) {
            cameraToButton[cameraMode] = MaterialButton::class.cast(
                layoutInflater.inflate(
                    R.layout.camera_mode_button, this, false
                )
            ).apply {
                setText(
                    when (cameraMode) {
                        CameraMode.PHOTO -> R.string.camera_mode_photo
                        CameraMode.VIDEO -> R.string.camera_mode_video
                        CameraMode.QR -> R.string.camera_mode_qr
                    }
                )
                setOnClickListener { onModeSelectedCallback(cameraMode) }
            }.also {
                cameraModeButtonsLinearLayout.addView(it)
            }
        }

        // keep the highlight on the selected label whenever the labels move
        cameraModeButtonsLinearLayout.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            post { snapHighlight() }
        }
    }

    fun setCurrentCameraMode(cameraMode: CameraMode) {
        currentCameraMode = cameraMode
        val currentCameraModeButton = activeExtra?.takeIf {
            cameraMode == CameraMode.PHOTO && extraSupported[it] == true
        } ?: cameraToButton[cameraMode] ?: throw Exception("No button for $cameraMode")

        highlightTarget = currentCameraModeButton
        // bring the selected mode into view
        cameraModeScroll.post {
            val target = currentCameraModeButton.x + currentCameraModeButton.width / 2f -
                    cameraModeScroll.width / 2f
            cameraModeScroll.smoothScrollTo(target.toInt().coerceAtLeast(0), 0)
        }
        cameraToButton.values.forEach { it.isEnabled = it !== currentCameraModeButton }
        extraButtons.forEach { it.isEnabled = it !== currentCameraModeButton }

        // Animate camera mode change
        doOnLayout {
            highlightAnimating = true
            // Animate position
            ValueAnimator.ofFloat(
                cameraModeHighlightButton.x, cameraModeButtonsLinearLayout.x + currentCameraModeButton.x
            ).apply {
                addUpdateListener { valueAnimator ->
                    cameraModeHighlightButton.x = valueAnimator.animatedValue as Float
                }
                addListener(object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: android.animation.Animator) {
                        highlightAnimating = false
                        snapHighlight()
                    }
                })
            }.start()

            // Animate width
            ValueAnimator.ofInt(
                cameraModeHighlightButton.width, currentCameraModeButton.width
            ).apply {
                addUpdateListener { valueAnimator ->
                    cameraModeHighlightButton.width = valueAnimator.animatedValue as Int
                }
            }.start()
        }
    }

    private fun snapHighlight() {
        if (highlightAnimating) return
        val target = highlightTarget ?: return
        if (target.width == 0) return
        cameraModeHighlightButton.x = cameraModeButtonsLinearLayout.x + target.x
        if (cameraModeHighlightButton.width != target.width) {
            cameraModeHighlightButton.width = target.width
        }
    }

    fun setInSingleCaptureMode(inSingleCaptureMode: Boolean) {
        this.inSingleCaptureMode = inSingleCaptureMode

        updateButtons()
    }

    fun setCameraState(cameraState: CameraState) {
        this.cameraState = cameraState

        // Update video duration button
        videoDurationButton.isVisible = cameraState.isRecordingVideo

        updateButtons()
    }

    fun setVideoRecordingDuration(duration: Long) {
        videoDurationButton.text = TimeUtils.convertNanosToString(duration)
    }

    private fun updateButtons() {
        cameraModeHighlightButton.isInvisible = cameraState.isRecordingVideo || inSingleCaptureMode
        cameraToButton.forEach {
            it.value.isInvisible = cameraState.isRecordingVideo || inSingleCaptureMode
        }
        val hide = cameraState.isRecordingVideo || inSingleCaptureMode
        extraButtons.forEach { b ->
            b.visibility = when {
                extraSupported[b] != true -> android.view.View.GONE
                hide -> android.view.View.INVISIBLE
                else -> android.view.View.VISIBLE
            }
        }
    }
}
