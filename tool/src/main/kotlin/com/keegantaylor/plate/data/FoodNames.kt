package com.keegantaylor.plate.data

/**
 * Tidies product names from Open Food Facts before they're shown or saved, so a list of
 * scanned foods reads like one you typed yourself:
 *
 *   "CHOCOLATE CHIP ENERGY BAR"       -> "Chocolate Chip Energy Bar"
 *   "Pâtes linguine collezione 500g"  -> English name picked upstream; sizes dropped here
 *   "Greek Yogurt 32 oz"              -> "Greek Yogurt"
 *   "Sparkling Water 12 x 355 ml"     -> "Sparkling Water"
 *
 * Mixed-case names are left alone, so brand styling like "RXBAR" inside a normal name survives.
 * The result is still editable on the check-label screen.
 */
object FoodNames {

    private val SMALL_WORDS = setOf("a", "an", "and", "as", "at", "by", "for", "in", "of", "on", "or", "the", "to", "with", "n", "'n'", "n'")

    // "500g", "16 oz", "1.5 lb", "11 fl oz", "12 x 355 ml", "6ct", "(32 oz)", "n.13"
    // grams are only dropped at the end ("Bars 500g"), so claims like "30g Protein Shake" stay
    private const val UNIT = "(?:kg|ml|cl|dl|l|ltr|oz|fl\\.?\\s?oz|lb|lbs|ct|count|pk|pack)"
    private const val ANY_UNIT = "(?:mg|g|gr|kg|ml|cl|dl|l|ltr|oz|fl\\.?\\s?oz|lb|lbs|ct|count|pk|pack)"
    private val SIZES = listOf(
        Regex("""\(\s*\d+(?:[.,]\d+)?\s*(?:x\s*\d+(?:[.,]\d+)?\s*)?$ANY_UNIT\.?\s*\)""", RegexOption.IGNORE_CASE),
        Regex("""\b\d+\s*[x×]\s*\d+(?:[.,]\d+)?\s*$ANY_UNIT\b\.?""", RegexOption.IGNORE_CASE),
        Regex("""\b\d+(?:[.,]\d+)?\s*$ANY_UNIT\.?\s*$""", RegexOption.IGNORE_CASE),
        Regex("""\b\d+(?:[.,]\d+)?\s*$UNIT\b\.?""", RegexOption.IGNORE_CASE),
        Regex("""\bn[o°]?\.\s?\d+\b""", RegexOption.IGNORE_CASE),
    )

    fun clean(raw: String): String {
        var s = raw.replace(Regex("\\s+"), " ").trim()
        val withoutSizes = SIZES.fold(s) { acc, r -> acc.replace(r, " ") }.replace(Regex("\\s+"), " ").trim()
        // a name that was nothing but a size keeps it
        if (withoutSizes.any(Char::isLetter)) s = withoutSizes
        s = s.trim(' ', '-', ',', '·', '|', '/', ':')
        if (shouting(s) || whispering(s)) s = titleCase(s)
        return s.ifEmpty { raw.trim() }
    }

    private fun letters(s: String) = s.filter(Char::isLetter)

    /** All capitals, and more than a short acronym. */
    private fun shouting(s: String): Boolean {
        val l = letters(s)
        return l.length > 4 && l.all(Char::isUpperCase)
    }

    private fun whispering(s: String): Boolean {
        val l = letters(s)
        return l.length > 1 && l.all(Char::isLowerCase)
    }

    private fun titleCase(s: String): String = s.split(' ').mapIndexed { i, word ->
        val lower = word.lowercase()
        when {
            word.any(Char::isDigit) -> lower // 80/20, 0%, 2x
            i > 0 && lower in SMALL_WORDS -> lower
            else -> lower.split('-').joinToString("-") { part -> part.replaceFirstChar(Char::titlecase) }
        }
    }.joinToString(" ")
}
