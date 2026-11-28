package dk.schulz.quiettype.accessibility

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import dk.schulz.quiettype.R

/**
 * Presentation values the accessibility service computes for the overlay.
 */
internal data class OverlayPresentation(
    val label: String,
    val color: Int,
    val isCorrectionEnabled: Boolean,
)

/**
 * Owns the floating dictation overlay view tree: construction, presentation
 * updates, and window attach/detach. Holds direct references to the parts
 * that change at runtime (the mic-state label and the Fix button) instead of
 * relying on child-view indices. The accessibility service supplies state
 * through [presentationFactory] and behavior through the touch listeners and
 * click callbacks.
 */
internal class OverlayViewController(
    private val context: Context,
    private val windowManager: WindowManager,
    private val layoutParamsFactory: () -> WindowManager.LayoutParams,
    private val presentationFactory: () -> OverlayPresentation,
    private val dragTouchListenerFactory: () -> View.OnTouchListener,
    private val dictationTouchListenerFactory: () -> View.OnTouchListener,
    private val onFixClicked: () -> Unit,
    private val onHideClicked: () -> Unit,
) {
    private val density = context.resources.displayMetrics.density
    private var container: LinearLayout? = null
    private var micLabel: TextView? = null
    private var fixButton: TextView? = null

    fun showOrUpdate() {
        val existing = container
        if (existing != null) {
            updatePresentation(existing)
            return
        }

        val handle = overlayPart("☰").apply {
            contentDescription = context.getString(R.string.overlay_content_drag)
            setOnTouchListener(dragTouchListenerFactory())
        }
        val mic = overlayPart("").apply {
            setOnTouchListener(dictationTouchListenerFactory())
        }
        val correct = overlayPart(context.getString(R.string.overlay_action_fix)).apply {
            contentDescription = context.getString(R.string.overlay_content_fix)
            setOnClickListener { onFixClicked() }
        }
        val hide = overlayPart("×").apply {
            contentDescription = context.getString(R.string.overlay_content_hide)
            setOnClickListener { onHideClicked() }
        }
        val newContainer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            elevation = dp(6).toFloat()
            setPadding(dp(3), dp(2), dp(3), dp(2))
        }
        newContainer.addView(handle)
        newContainer.addView(mic)
        newContainer.addView(correct)
        newContainer.addView(hide)
        micLabel = mic
        fixButton = correct
        updatePresentation(newContainer)

        windowManager.addView(newContainer, layoutParamsFactory())
        container = newContainer
    }

    fun updateIfAttached() {
        container?.let { updatePresentation(it) }
    }

    fun hide() {
        container?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        container = null
        micLabel = null
        fixButton = null
    }

    private fun updatePresentation(view: LinearLayout) {
        val presentation = presentationFactory()
        view.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(28).toFloat()
            setColor(presentation.color)
        }
        view.contentDescription = presentation.label
        micLabel?.apply {
            text = presentation.label
            contentDescription = presentation.label
        }
        fixButton?.apply {
            visibility = if (presentation.isCorrectionEnabled) View.VISIBLE else View.GONE
            isEnabled = presentation.isCorrectionEnabled
        }
    }

    private fun overlayPart(label: String): TextView = TextView(context).apply {
        text = label
        textSize = 16f
        gravity = Gravity.CENTER
        minWidth = dp(48)
        minHeight = dp(40)
        setPadding(dp(10), dp(4), dp(10), dp(4))
        setTextColor(0xFFFFFFFF.toInt())
    }

    private fun dp(value: Int): Int = (value * density).toInt()
}
