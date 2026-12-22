package eyeaccess.spike.pointer

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import eyeaccess.core.model.ScreenPoint

/**
 * The system pointer's two overlay windows (ADR-046), both of the accessibility-overlay type that
 * only an accessibility service can add:
 * - the pointer ring with the dwell progress, over the whole screen, which takes no touches, so
 *   the pointer's own taps and the user's touches reach the app below;
 * - the action bar at the top, whose buttons also work by touch.
 *
 * Main thread only.
 */
internal class PointerOverlay(
    private val context: Context,
    onTarget: (BarTarget) -> Unit,
    private val onSize: (widthPx: Int, heightPx: Int) -> Unit,
) {
    private val windowManager: WindowManager = context.getSystemService(WindowManager::class.java)
    private val ring = PointerRingView(context) { w, h -> onSize(w, h) }
    private val bar = ActionBarView(context, onTarget)
    private var attached = false

    fun attach() {
        if (attached) return
        windowManager.addView(bar, barParams())
        windowManager.addView(ring, ringParams())
        attached = true
    }

    fun detach() {
        if (!attached) return
        windowManager.removeViewImmediate(ring)
        windowManager.removeViewImmediate(bar)
        attached = false
    }

    /** Shows the bar and the ring, or hides them while EyeAccess is open or the screen is off. */
    fun setShown(shown: Boolean) {
        bar.visibility = if (shown) View.VISIBLE else View.GONE
        // The ring stays laid out while hidden, so a rotation still reports the new screen size.
        ring.visibility = if (shown) View.VISIBLE else View.INVISIBLE
        if (!shown) clearPointer()
    }

    fun setStatus(text: String?) = bar.setStatus(text)

    /** The status line's text, for the instrumented test; null while there is none. */
    val statusText: String? get() = bar.shownStatus

    fun setPaused(paused: Boolean) = bar.setPaused(paused)

    /** The bar target at [point] (screen pixels), or null. */
    fun targetAt(point: ScreenPoint): BarTarget? = bar.targetAt(point)

    /** The bar targets' bounds on the screen, for the instrumented test. */
    fun targetBounds(): Map<BarTarget, Rect> = bar.targetBounds()

    /** Draws the pointer at [pointer] and the dwell progress at [focus] or on [target]. */
    fun drawPointer(pointer: ScreenPoint?, focus: ScreenPoint?, progress: Float, target: BarTarget?) {
        ring.draw(pointer, focus ?: pointer.takeIf { target != null }, progress)
        bar.highlight(target)
    }

    fun clearPointer() {
        ring.draw(null, null, 0f)
        bar.highlight(null)
    }

    private fun ringParams() = WindowManager.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) setFitInsetsTypes(0)
        title = "EyeAccess pointer"
    }

    private fun barParams() = WindowManager.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP
        title = "EyeAccess pointer bar"
    }
}

/** The pointer ring and the dwell progress. Decorative for accessibility services. */
@SuppressLint("ViewConstructor")
internal class PointerRingView(
    context: Context,
    private val onSize: (Int, Int) -> Unit,
) : View(context) {

    private val density = resources.displayMetrics.density
    private val location = IntArray(2)
    private var pointer: ScreenPoint? = null
    private var focus: ScreenPoint? = null
    private var progress = 0f

    private val outline = stroke(Color.BLACK, 6f)
    private val ring = stroke(Color.YELLOW, 3f)
    private val arcOutline = stroke(Color.BLACK, 10f)
    private val arc = stroke(Color.YELLOW, 6f).apply { strokeCap = Paint.Cap.ROUND }
    private val arcBounds = RectF()

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    private fun stroke(color: Int, widthDp: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = widthDp * density
        this.color = color
    }

    fun draw(pointer: ScreenPoint?, focus: ScreenPoint?, progress: Float) {
        if (pointer == this.pointer && focus == this.focus && progress == this.progress) return
        this.pointer = pointer
        this.focus = focus
        this.progress = progress
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) onSize(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        // Samples are in screen pixels; this window may not start at the screen's corner.
        getLocationOnScreen(location)
        val dx = location[0].toFloat()
        val dy = location[1].toFloat()
        pointer?.let { p ->
            val r = RING_RADIUS_DP * density
            canvas.drawCircle(p.x - dx, p.y - dy, r, outline)
            canvas.drawCircle(p.x - dx, p.y - dy, r, ring)
        }
        val f = focus
        if (f != null && progress > 0f) {
            val r = ARC_RADIUS_DP * density
            arcBounds.set(f.x - dx - r, f.y - dy - r, f.x - dx + r, f.y - dy + r)
            canvas.drawArc(arcBounds, -90f, 360f * progress, false, arcOutline)
            canvas.drawArc(arcBounds, -90f, 360f * progress, false, arc)
        }
    }

    private companion object {
        const val RING_RADIUS_DP = 14f
        const val ARC_RADIUS_DP = 28f
    }
}

/**
 * The action bar: two rows of four large buttons, and a status line below them. The status comes
 * and goes while the user is aiming, so it must never move a button.
 */
@SuppressLint("ViewConstructor")
internal class ActionBarView(
    context: Context,
    private val onTarget: (BarTarget) -> Unit,
) : LinearLayout(context) {

    private val density = resources.displayMetrics.density
    private val status = TextView(context)
    private val buttons = LinkedHashMap<BarTarget, Button>()
    private val location = IntArray(2)
    private var highlighted: BarTarget? = null
    private var paused = false
    var shownStatus: String? = null
        private set

    init {
        orientation = VERTICAL
        setBackgroundColor(BAR_BACKGROUND)
        val padding = (4 * density).toInt()
        setPadding(padding, padding, padding, padding)
        status.setTextColor(Color.WHITE)
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        status.setPadding(padding * 2, padding, padding * 2, padding)
        status.visibility = GONE
        addRow(listOf(BarTarget.BACK, BarTarget.HOME, BarTarget.RECENTS, BarTarget.NOTIFICATIONS))
        addRow(listOf(BarTarget.SCROLL_UP, BarTarget.SCROLL_DOWN, BarTarget.PAUSE, BarTarget.TURN_OFF))
        addView(status, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    private fun addRow(targets: List<BarTarget>) {
        val row = LinearLayout(context)
        row.orientation = HORIZONTAL
        for (target in targets) {
            val button = Button(context)
            button.text = context.getString(labelOf(target))
            button.isAllCaps = false
            button.setTextColor(Color.WHITE)
            button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            button.minHeight = (BUTTON_HEIGHT_DP * density).toInt()
            button.background = buttonBackground(highlight = false)
            button.setOnClickListener { onTarget(target) }
            val margin = (3 * density).toInt()
            row.addView(button, LayoutParams(0, (BUTTON_HEIGHT_DP * density).toInt(), 1f).apply { setMargins(margin, margin, margin, margin) })
            buttons[target] = button
        }
        addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    private fun labelOf(target: BarTarget): Int = when (target) {
        BarTarget.BACK -> R.string.pointer_back
        BarTarget.HOME -> R.string.pointer_home
        BarTarget.RECENTS -> R.string.pointer_recents
        BarTarget.NOTIFICATIONS -> R.string.pointer_notifications
        BarTarget.SCROLL_UP -> R.string.pointer_scroll_up
        BarTarget.SCROLL_DOWN -> R.string.pointer_scroll_down
        BarTarget.PAUSE -> if (paused) R.string.pointer_resume else R.string.pointer_pause
        BarTarget.TURN_OFF -> R.string.pointer_turn_off
    }

    private fun buttonBackground(highlight: Boolean) = GradientDrawable().apply {
        setColor(BUTTON_BACKGROUND)
        cornerRadius = 12 * density
        if (highlight) setStroke((5 * density).toInt(), Color.YELLOW) else setStroke((2 * density).toInt(), Color.WHITE)
    }

    /** Shows [text] below the buttons, or no status line; called for every sample, so unchanged text is skipped. */
    fun setStatus(text: String?) {
        if (text == shownStatus) return
        shownStatus = text
        status.text = text.orEmpty()
        status.visibility = if (text == null) GONE else VISIBLE
    }

    fun setPaused(paused: Boolean) {
        this.paused = paused
        buttons[BarTarget.PAUSE]?.text = context.getString(labelOf(BarTarget.PAUSE))
        for ((target, button) in buttons) button.alpha = if (paused && target != BarTarget.PAUSE) DIMMED_ALPHA else 1f
    }

    fun highlight(target: BarTarget?) {
        if (target == highlighted) return
        highlighted?.let { buttons[it]?.background = buttonBackground(highlight = false) }
        target?.let { buttons[it]?.background = buttonBackground(highlight = true) }
        highlighted = target
    }

    fun targetAt(point: ScreenPoint): BarTarget? {
        if (visibility != VISIBLE) return null
        val x = point.x.toInt()
        val y = point.y.toInt()
        return targetBounds().entries.firstOrNull { it.value.contains(x, y) }?.key
    }

    /**
     * Where the laid-out buttons are on the screen now. Not kept from the last layout: Android
     * moves the bar, without laying it out again, when the app below hides its status bar.
     */
    fun targetBounds(): Map<BarTarget, Rect> = buildMap {
        for ((target, button) in buttons) {
            if (button.width == 0) continue
            button.getLocationOnScreen(location)
            put(target, Rect(location[0], location[1], location[0] + button.width, location[1] + button.height))
        }
    }

    private companion object {
        const val BUTTON_HEIGHT_DP = 72f
        const val DIMMED_ALPHA = 0.45f
        val BAR_BACKGROUND = Color.argb(235, 0, 0, 0)
        val BUTTON_BACKGROUND = Color.rgb(32, 32, 32)
    }
}
