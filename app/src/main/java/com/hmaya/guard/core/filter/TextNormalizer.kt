package com.hmaya.guard.core.filter

import java.text.Normalizer
import java.util.Locale

/**
 * Normalises text so keyword matching survives case, accents, Arabic spelling
 * variants (hamza forms, taa marbuta, tashkeel, tatweel) and simple leetspeak.
 */
object TextNormalizer {

    private val combiningMarks = Regex("\\p{Mn}+")
    private const val TATWEEL = 'ـ'

    private val arabicFolding = mapOf(
        'أ' to 'ا', 'إ' to 'ا', 'آ' to 'ا', 'ٱ' to 'ا',
        'ة' to 'ه', 'ى' to 'ي', 'ؤ' to 'و', 'ئ' to 'ي',
    )

    private val leetFolding = mapOf(
        '0' to 'o', '1' to 'i', '3' to 'e', '4' to 'a',
        '5' to 's', '7' to 't', '@' to 'a', '$' to 's',
    )

    fun normalize(text: String): String {
        val withoutMarks = combiningMarks.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "")
        val folded = StringBuilder(withoutMarks.length)
        for (ch in withoutMarks) {
            if (ch == TATWEEL) continue
            folded.append(arabicFolding[ch] ?: ch)
        }
        return folded.toString().lowercase(Locale.ROOT)
    }

    /** Applies leetspeak folding to an already [normalize]d string ("p0rn" -> "porn"). */
    fun foldLeet(normalized: String): String =
        buildString(normalized.length) { normalized.forEach { append(leetFolding[it] ?: it) } }
}
