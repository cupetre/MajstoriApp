package mk.rapportino.app.data

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/** Number formatting that follows the phone's language: 6.5 in English, 6,5 in Macedonian. */
object Format {
    fun number(value: Double?, locale: Locale = Locale.getDefault()): String? =
        value?.let { DecimalFormat("0.##", DecimalFormatSymbols.getInstance(locale)).format(it) }

    /** Groups thousands the local way: 28,800 in English, 28.800 in Macedonian. */
    fun money(value: Long, locale: Locale = Locale.getDefault()): String =
        DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(locale)).format(value)
}
