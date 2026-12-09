package me.mpairwelauben.rental.shared

import kotlin.jvm.JvmInline

/** A driving permit number: 6 to 12 capital letters and digits, with at least two digits. */
@JvmInline
value class PermitNumber private constructor(val value: String) {
    companion object {
        private val candidate = Regex("\\b[A-Z0-9]{6,12}\\b")

        fun parse(raw: String): PermitNumber? {
            val cleaned = raw.trim().uppercase().replace(" ", "")
            return if (candidate.matches(cleaned) && cleaned.count { it.isDigit() } >= 2) PermitNumber(cleaned) else null
        }

        /**
         * Picks the permit number out of text recognised from a photo of the permit. Prefers the token
         * right after a "No" or "Number" label, then the longest token that looks like a number.
         */
        fun findIn(recognisedText: String): PermitNumber? {
            val text = recognisedText.uppercase()
            val labelled = Regex("\\b(?:NO|NUMBER)\\b[.:]?\\s*([A-Z0-9 ]{6,14})").find(text)
            labelled?.groupValues?.get(1)?.let { parse(it.trim())?.let { found -> return found } }
            return candidate.findAll(text)
                .mapNotNull { parse(it.value) }
                .filterNot { it.value.all(Char::isDigit) && it.value.length == 8 && it.value.startsWith("20") } // dates such as 20261231
                .maxByOrNull { it.value.length }
        }
    }
}
