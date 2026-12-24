package eyeaccess.releasecheck

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream

/**
 * Pictures of the release build's screens, kept in the test app's own folder until
 * scripts/release_check.py fetches them. Full-size PNG files without transparency, the format
 * Google Play accepts for a store listing, and small copies for a quick look.
 *
 * Only this test makes pictures of the app. The app itself never does (TP-PRIV-05).
 */
internal object Screenshots {
    private val folder: File by lazy {
        File(requireNotNull(InstrumentationRegistry.getInstrumentation().context.getExternalFilesDir(null)), "screens")
    }

    /** What is on the display now, or null if Android refuses, as it does for a password. */
    fun capture(): Bitmap? {
        val screen = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return null
        return screen.copy(Bitmap.Config.ARGB_8888, false)?.apply { setHasAlpha(false) }
    }

    /** As [capture], once two pictures in a row are the same, or the last one of a screen that always moves. */
    fun captureStill(): Bitmap? {
        var picture = capture() ?: return null
        repeat(MAX_TRIES) {
            SystemClock.sleep(PAUSE_MILLIS)
            val next = capture() ?: return picture
            if (next.sameAs(picture)) return next
            picture = next
        }
        return picture
    }

    fun save(name: String, screen: Bitmap? = capture()) {
        if (screen == null) return
        write(File(folder, "$name.png"), screen, Bitmap.CompressFormat.PNG, 100)
        val small = Bitmap.createScaledBitmap(screen, screen.width / SMALL_DIVISOR, screen.height / SMALL_DIVISOR, true)
        write(File(folder, "small/$name.jpg"), small, Bitmap.CompressFormat.JPEG, SMALL_QUALITY)
    }

    private fun write(file: File, bitmap: Bitmap, format: Bitmap.CompressFormat, quality: Int) {
        file.parentFile?.mkdirs()
        FileOutputStream(file).use { check(bitmap.compress(format, quality, it)) { "Could not write ${file.name}" } }
    }

    private const val MAX_TRIES = 5
    private const val PAUSE_MILLIS = 150L
    private const val SMALL_DIVISOR = 3
    private const val SMALL_QUALITY = 60
}
