package eyeaccess.feature.settings

import java.text.NumberFormat
import java.util.Locale

/** Formats a dwell time in seconds with one decimal, using [locale]'s decimal separator. */
internal fun formatDwellSeconds(millis: Int, locale: Locale): String {
    val format = NumberFormat.getNumberInstance(locale)
    format.minimumFractionDigits = 1
    format.maximumFractionDigits = 1
    return format.format(millis / 1_000.0)
}
