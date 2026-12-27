package eyeaccess.core.ui

import android.view.Window
import android.view.WindowManager

/**
 * Keeps the phone's own keyboard closed in this window for good (ADR-054). In EyeAccess everything
 * is typed with its own keyboard, which works without a touch. The phone's covers half the screen,
 * the pointer cannot use it, and a web page asks for it whenever one of its fields gets the focus.
 *
 * Call it before the window is shown, and never clear the flag again: on Android 9 a window that
 * once could have the phone's keyboard may still get it afterwards.
 */
fun Window.keepPhoneKeyboardClosed() = addFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
