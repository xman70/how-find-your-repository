package eyeaccess.app.language

import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
import androidx.annotation.RequiresApi
import eyeaccess.feature.settings.LanguageChoice

/**
 * The interface language chosen inside EyeAccess (ADR-042). Android 13 and later keep a language
 * for each app and offer it through [LocaleManager]; Android keeps the choice, so EyeAccess stores
 * nothing. A change is a configuration change, after which Android shows the activity again in the
 * new language. On Android 9 to 12 EyeAccess follows the phone's language and offers no choice.
 */
object AppLanguage {

    /** The current choice, or null on Android 12 and earlier, where there is nothing to choose. */
    fun current(context: Context): LanguageChoice? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Api33.current(context) else null

    /** Sets the choice. Does nothing on Android 12 and earlier. Main thread. */
    fun set(context: Context, choice: LanguageChoice) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Api33.set(context, choice)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private object Api33 {

        fun current(context: Context): LanguageChoice {
            val locales = context.getSystemService(LocaleManager::class.java)?.getApplicationLocales()
            if (locales == null || locales.isEmpty) return LanguageChoice.PHONE
            return when (locales.get(0)?.language) {
                "el" -> LanguageChoice.GREEK
                "en" -> LanguageChoice.ENGLISH
                else -> LanguageChoice.PHONE
            }
        }

        fun set(context: Context, choice: LanguageChoice) {
            val locales = when (choice) {
                LanguageChoice.PHONE -> LocaleList.getEmptyLocaleList()
                LanguageChoice.ENGLISH -> LocaleList.forLanguageTags("en")
                LanguageChoice.GREEK -> LocaleList.forLanguageTags("el")
            }
            context.getSystemService(LocaleManager::class.java)?.setApplicationLocales(locales)
        }
    }
}
