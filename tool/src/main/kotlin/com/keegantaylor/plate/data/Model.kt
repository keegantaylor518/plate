package com.keegantaylor.plate.data

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/**
 * Calories and grams for one serving, or a total. Whole numbers: nobody weighs protein to the decimal.
 *
 * Fiber, added sugar and sodium are optional: null means "not known" (a quick add that didn't include
 * them), which is different from 0. Sodium is in milligrams, as on a US label.
 */
@Serializable
data class Macros(
    val kcal: Int = 0,
    val protein: Int = 0,
    val carbs: Int = 0,
    val fat: Int = 0,
    val fiber: Int? = null,
    val addedSugar: Int? = null, // added sugar only: the sugar in milk and fruit doesn't count
    val sodium: Int? = null,
) {
    /** Known values add up; an unknown on one side doesn't erase what's known on the other. */
    operator fun plus(o: Macros) = Macros(
        kcal + o.kcal, protein + o.protein, carbs + o.carbs, fat + o.fat,
        addKnown(fiber, o.fiber), addKnown(addedSugar, o.addedSugar), addKnown(sodium, o.sodium),
    )

    fun times(servings: Double) = Macros(
        (kcal * servings).roundToInt(),
        (protein * servings).roundToInt(),
        (carbs * servings).roundToInt(),
        (fat * servings).roundToInt(),
        fiber?.let { (it * servings).roundToInt() },
        addedSugar?.let { (it * servings).roundToInt() },
        sodium?.let { (it * servings).roundToInt() },
    )

    val isEmpty get() = kcal == 0 && protein == 0 && carbs == 0 && fat == 0

    /** True when fiber, added sugar and sodium are all known. */
    val hasMicros get() = fiber != null && addedSugar != null && sodium != null

    companion object {
        val ZERO = Macros()
        private fun addKnown(a: Int?, b: Int?) = if (a == null && b == null) null else (a ?: 0) + (b ?: 0)
    }
}

/** A supplement on the daily checklist. No numbers: the question is only whether you took it. */
@Serializable
data class Supplement(
    val id: String,
    val name: String,
    val dose: String? = null, // free text, e.g. "5 g" or "2 capsules"
)

/** Something you eat often, saved by name so logging it is one tap. */
@Serializable
data class Food(
    val id: String,
    val name: String,
    val perServing: Macros,
    val uses: Int = 0,
    val lastUsedMillis: Long = 0,
    /** Set when the food came from a scan, so the next scan of it needs no lookup. */
    val barcode: String? = null,
    /** Open Food Facts' Nutri-Score, "a" to "e", for scanned foods that have one. */
    val nutriScore: String? = null,
)

/** One thing eaten on one day. Per-serving values are copied in, so editing a saved food never rewrites history. */
@Serializable
data class Entry(
    val id: String,
    val time: String, // HH:mm, local
    val name: String,
    val perServing: Macros,
    val servings: Double = 1.0,
    val foodId: String? = null,
) {
    val total: Macros get() = perServing.times(servings)
}

@Serializable
data class DayLog(
    val date: String, // yyyy-MM-dd
    val entries: List<Entry> = emptyList(),
    /** Ids of the supplements checked off this day. */
    val taken: List<String> = emptyList(),
) {
    val total: Macros get() = entries.fold(Macros.ZERO) { acc, e -> acc + e.total }

    /** How many entries know their fiber, added sugar and sodium, so a partial total can say so. */
    val microsKnown: Int get() = entries.count { it.perServing.hasMicros }
}

@Serializable
data class Goals(
    val kcal: Int? = null,
    val protein: Int? = null,
    val carbs: Int? = null,
    val fat: Int? = null,
)

@Serializable
data class Settings(
    val goals: Goals = Goals(),
    val trackCarbsFat: Boolean = false,
    val trackMicros: Boolean = false,
    val supplements: List<Supplement> = emptyList(),
)

/** Averages count only days that have entries, so a day you didn't log doesn't read as a day you didn't eat. */
data class WeekSummary(
    val days: List<DayLog>,
) {
    val loggedDays: List<DayLog> get() = days.filter { it.entries.isNotEmpty() }
    val average: Macros?
        get() {
            val logged = loggedDays
            if (logged.isEmpty()) return null
            val sum = logged.fold(Macros.ZERO) { acc, d -> acc + d.total }
            val n = logged.size.toDouble()
            fun avgOf(pick: (Macros) -> Int?): Int? {
                val known = logged.mapNotNull { pick(it.total) }
                return if (known.isEmpty()) null else (known.sum() / known.size.toDouble()).roundToInt()
            }
            return Macros(
                (sum.kcal / n).roundToInt(),
                (sum.protein / n).roundToInt(),
                (sum.carbs / n).roundToInt(),
                (sum.fat / n).roundToInt(),
                avgOf { it.fiber },
                avgOf { it.addedSugar },
                avgOf { it.sodium },
            )
        }

    /** How many of this week's days, up to and including [today], had [supplementId] checked off. */
    fun takenDays(supplementId: String, today: java.time.LocalDate): Pair<Int, Int> {
        val upTo = days.filter { !java.time.LocalDate.parse(it.date).isAfter(today) }
        return upTo.count { supplementId in it.taken } to upTo.size
    }
}

object Servings {
    const val STEP = 0.5
    const val MIN = 0.5
    const val MAX = 20.0

    fun up(s: Double) = (s + STEP).coerceAtMost(MAX)
    fun down(s: Double) = (s - STEP).coerceAtLeast(MIN)

    fun label(s: Double): String {
        val n = if (s % 1.0 == 0.0) s.toInt().toString() else s.toString()
        return if (s == 1.0) "1 serving" else "$n servings"
    }
}

/**
 * Saved-food search: every word typed must appear somewhere in the name, in any order, ignoring
 * case ("whey oat" finds "Oats + whey"). Keeps the list's existing most-used-first order.
 */
fun List<Food>.search(query: String): List<Food> {
    val terms = query.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (terms.isEmpty()) return this
    return filter { f -> val name = f.name.lowercase(); terms.all { it in name } }
}

/**
 * A day is on target when calories land within 10% of the goal and protein reaches its goal.
 * Only goals that are set count; with neither set there is no target (null).
 */
object Target {
    const val KCAL_TOLERANCE = 0.10

    fun onTarget(total: Macros, goals: Goals): Boolean? {
        val kcal = goals.kcal
        val protein = goals.protein
        if (kcal == null && protein == null) return null
        val kcalOk = kcal == null || kotlin.math.abs(total.kcal - kcal) <= kcal * KCAL_TOLERANCE
        val proteinOk = protein == null || total.protein >= protein
        return kcalOk && proteinOk
    }
}

/** "B" for "b"; null for Open Food Facts' "unknown" and "not-applicable". */
fun nutriScoreLabel(grade: String?): String? =
    grade?.trim()?.lowercase()?.takeIf { it.length == 1 && it[0] in 'a'..'e' }?.uppercase()
