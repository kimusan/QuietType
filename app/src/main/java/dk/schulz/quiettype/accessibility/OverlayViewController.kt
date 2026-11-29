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
)

/**
 * Owns the floating dictation overlay view tree: construction, presentation
 * updates, and window attach/detach. Holds direct references to the parts
 * that change at runtime (the mic-state label and the Fix button) instead of
 * relying on child-view indices. The accessibility service supplies state
 * through [presentationFactory] and behavior through the touch listeners and
 * click callbacks.
 *
 * Two shapes: the full control row (handle, mic, Fix, hide) and the
 * collapsed mic-only bubble ([collapsedFactory]) — a small circle that is
 * both mic and move handle. Toggling the setting rebuilds the view; the
 * service decides the shape, the controller never reads settings itself.
 */
internal class OverlayViewController(
    private val context: Context,
    private val windowManager: WindowManager,
    private val layoutParamsFactory: () -> WindowManager.LayoutParams,
    private val presentationFactory: () -> OverlayPresentation,
    private val collapsedFactory: () -> Boolean,
    private val dragTouchListenerFactory: () -> View.OnTouchListener,
    private val dictationTouchListenerFactory: () -> View.OnTouchListener,
    private val collapsedTouchListenerFactory: () -> View.OnTouchListener,
    private val onFixClicked: () -> Unit,
    private val onHideClicked: () -> Unit,
) {
    private val density = context.resources.displayMetrics.density
    private var container: View? = null
    private var micLabel: TextView? = null
    private var discardHintActive = false
    private var builtCollapsed = false

    fun showOrUpdate() {
        val wantCollapsed = collapsedFactory()
        val existing = container
        if (existing != null && builtCollapsed == wantCollapsed) {
            updatePresentation(existing)
            return
        }
        if (existing != null) {
            // Shape toggle: the view trees differ, so rebuild from scratch.
            runCatching { windowManager.removeView(existing) }
            container = null
            micLabel = null
        }

        val newContainer = if (wantCollapsed) buildCollapsedBubble() else buildExpandedRow()
        builtCollapsed = wantCollapsed
        updatePresentation(newContainer)
        windowManager.addView(newContainer, layoutParamsFactory())
        container = newContainer
    }

    fun updateIfAttached() {
        container?.let { updatePresentation(it) }
    }

    /**
     * Re-applies the layout params when the effective position changed —
     * used for the IME-aware default placement, which follows the keyboard.
     * The comparison happens against the view's live params so an in-flight
     * drag (which mutates them directly) coexists with attach-time layout.
     */
    fun updateLayoutIfChanged() {
        val view = container ?: return
        val current = view.layoutParams as? WindowManager.LayoutParams ?: return
        val fresh = layoutParamsFactory()
        if (current.x == fresh.x && current.y == fresh.y) return
        runCatching { windowManager.updateViewLayout(view, fresh) }
    }

    fun hide() {
        container?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        container = null
        micLabel = null
        discardHintActive = false
    }

    /**
     * While the user drags the held mic past the discard threshold, the mic
     * label switches to the discard hint so the release is an informed
     * decision; any state change restores the normal label.
     */
    fun setDiscardHintActive(active: Boolean) {
        if (discardHintActive == active) return
        discardHintActive = active
        container?.let(::updatePresentation)
    }

    private fun buildExpandedRow(): LinearLayout {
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
        micLabel = mic
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            elevation = dp(6).toFloat()
            setPadding(dp(3), dp(2), dp(3), dp(2))
            addView(handle)
            addView(mic)
            addView(correct)
            addView(hide)
        }
    }

    private fun buildCollapsedBubble(): TextView {
        micLabel = null
        return TextView(context).apply {
            text = "⏺"
            textSize = 18f
            gravity = Gravity.CENTER
            minWidth = dp(48)
            minHeight = dp(48)
            elevation = dp(6).toFloat()
            setTextColor(0xFFFFFFFF.toInt())
            setOnTouchListener(collapsedTouchListenerFactory())
        }
    }

    private fun updatePresentation(view: View) {
        val presentation = presentationFactory()
        view.background = GradientDrawable().apply {
            shape = if (builtCollapsed) GradientDrawable.OVAL else GradientDrawable.RECTANGLE
            cornerRadius = dp(28).toFloat()
            setColor(presentation.color)
        }
        view.contentDescription = presentation.label
        if (builtCollapsed) {
            // The bubble is its own mic label: the glyph signals the armed
            // discard; the spoken content description carries the full state.
            val hintActive = discardHintActive
            view as TextView
            view.text = if (hintActive) "↺" else "⏺"
            view.contentDescription = if (hintActive) {
                context.getString(R.string.overlay_discard_hint)
            } else {
                presentation.label
            }
        } else {
            micLabel?.apply {
                val label = if (discardHintActive) {
                    context.getString(R.string.overlay_discard_hint)
                } else {
                    presentation.label
                }
                text = label
                contentDescription = label
            }
            // Fix is always available: without a correction model it runs the
            // built-in deterministic cleanup, and the result toast names the
            // backend that was used.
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
