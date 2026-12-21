package eyeaccess.spike.pointer

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * The user's consent to the system pointer (ADR-044 b, ADR-046): the only thing the pointer
 * stores. Given only by the "I agree" choice on the explanation screen; withdrawn there too.
 */
class PointerConsent(context: Context) {

    private val preferences: SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    val given: Boolean get() = preferences.getBoolean(KEY, false)

    fun give() {
        preferences.edit { putBoolean(KEY, true) }
    }

    fun withdraw() {
        preferences.edit { remove(KEY) }
    }

    /**
     * Calls [onWithdrawn], on the main thread, when the consent is withdrawn, until the returned
     * handle is closed. Only this class touches the stored consent (TEST_PLAN TP-PRIV-05).
     */
    fun onWithdrawn(onWithdrawn: () -> Unit): AutoCloseable {
        // The preferences hold the listener weakly, so the handle keeps it alive.
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key == KEY && !prefs.getBoolean(KEY, false)) onWithdrawn()
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        return AutoCloseable { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    private companion object {
        const val FILE = "eyeaccess_spike_pointer"
        const val KEY = "consent_given"
    }
}
