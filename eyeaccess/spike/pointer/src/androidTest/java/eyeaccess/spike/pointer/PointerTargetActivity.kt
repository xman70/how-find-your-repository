package eyeaccess.spike.pointer

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.FrameLayout
import eyeaccess.core.model.ScreenPoint
import java.util.concurrent.atomic.AtomicInteger

/** Test only: one large button in the middle of the screen that counts its clicks. */
class PointerTargetActivity : Activity() {

    val clicks = AtomicInteger(0)
    private lateinit var button: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val density = resources.displayMetrics.density
        button = Button(this).apply {
            text = "Target"
            setOnClickListener { clicks.incrementAndGet() }
        }
        val frame = FrameLayout(this)
        frame.addView(button, FrameLayout.LayoutParams((240 * density).toInt(), (160 * density).toInt(), Gravity.CENTER))
        setContentView(frame)
    }

    /** The button's centre in screen pixels. Main thread only. */
    fun buttonCentreOnScreen(): ScreenPoint {
        val location = IntArray(2)
        button.getLocationOnScreen(location)
        return ScreenPoint(location[0] + button.width / 2f, location[1] + button.height / 2f)
    }
}
