package com.keegantaylor.plate.debug

import com.keegantaylor.plate.data.FoodNames
import com.keegantaylor.plate.data.Goals
import com.keegantaylor.plate.data.Macros
import com.keegantaylor.plate.data.PlateStore
import java.time.LocalDate
import java.time.LocalTime
import kotlin.random.Random

/**
 * DEBUG BUILD ONLY (debug-seed branch). Fills a fresh install with three weeks of history built
 * from real Open Food Facts products (pulled 2026-12-05: English names, per-serving values
 * and Nutri-Scores as Open Food Facts lists them; names tidied the way a scan tidies them), plus a few home-made foods.
 */
object DebugSeed {

    class Product(val code: String, val name: String, val macros: Macros, val nutriScore: String?, val serving: String)

    /** Fiber g, added sugar g, sodium mg per serving from Open Food Facts (null where it lists none). */
    private val micros: Map<String, List<Int?>> = mapOf(
        "0643843714507" to listOf(0, 0, 250),
        "0051500255162" to listOf(2, 2, 140),
        "0742365264450" to listOf(0, 0, 135),
        "0888849000012" to listOf(12, 0, 0),
        "0857777004232" to listOf(5, 5, 190),
        "0875045182383" to listOf(null, null, 84),
        "8076809523509" to listOf(2, 0, 3),
        "0016000264694" to listOf(3, 11, 149),
        "0748927059113" to listOf(1, 0, 130),
        "0048500205723" to listOf(0, 0, 0),
        "0048121277079" to listOf(2, 5, 420),
        "0016000275263" to listOf(4, 1, 190),
        "0096619488827" to listOf(0, 0, 929),
        "0080000513090" to listOf(0, 1, 340),
        "0030000010402" to listOf(4, 0, 0),
        "08067308" to listOf(null, 0, 0),
        "0722252100900" to listOf(5, null, 0),  // listed as 1,090 g added sugar: bad data, left unknown
        "0705599011610" to listOf(5, 3, 450),
        "0689544083016" to listOf(0, 4, 41),
    )

    private fun F(code: String, name: String, kcal: Int, p: Int, c: Int, f: Int, ns: String?, serving: String): Product {
        val m = micros[code]
        return Product(code, name, Macros(kcal, p, c, f, fiber = m?.get(0), addedSugar = m?.get(1), sodium = m?.get(2)), ns, serving)
    }

    /** Saved as foods, with barcodes, so scanning one of these packages skips the lookup. */
    val products = listOf(
        F("0643843714507", "Premier Protein Vanilla Shake", 160, 30, 3, 3, null, "11 fl oz"),
        F("0051500255162", "Creamy Peanut Butter", 190, 7, 8, 16, "c", "1 serving (33 g)"),
        F("0742365264450", "Organic Whole Milk", 160, 8, 13, 8, "c", "1 portion (240 ml)"),
        F("0888849000012", "Chocolate Chip Cookie Dough", 190, 21, 22, 9, null, "1 serving (60 g)"),
        F("0857777004232", "Chocolate Sea Salt RXBAR", 200, 12, 23, 8, "d", "1 bar (52 g)"),
        F("0875045182383", "Grass Fed Ground Beef 80/20", 314, 21, 0, 25, "d", "4 ONZ (112 g)"),
        F("8076809523509", "Barilla Linguine n.13", 287, 10, 57, 2, "a", "80 g"),
        F("0016000264694", "Oats 'N Honey Granola Bars", 190, 3, 29, 8, "d", "42 g"),
        F("0748927059113", "Gold Standard 100% Whey Extreme Milk Chocolate", 120, 24, 3, 2, null, "1 scoop (32 g)"),
        F("0048500205723", "No Calcium OJ", 108, 2, 26, 0, "c", "240ml"),
        F("0048121277079", "Plain Bagels", 270, 10, 49, 1, "c", "1 portion (95 g)"),
        F("0016000275263", "Cheerios", 140, 5, 29, 2, "c", "1 ½ cup (39 g)"),
        F("0096619488827", "Chunk Chicken Breast", 206, 42, 2, 3, "a", "1 Lata drenada (211.2 g)"),
        F("0080000513090", "Tuna Creations Lemon Pepper", 80, 16, 1, 1, "a", "74.0g"),
        F("0030000010402", "Old Fashioned Oats", 150, 5, 27, 3, "a", "1/2 cup dry (40 g)"),
        F("08067308", "Chunk Light Tuna", 89, 20, 0, 0, "a", "1 can (113 g)"),
        F("0722252100900", "CHOCOLATE CHIP ENERGY BAR", 250, 10, 43, 6, null, "1 bar (68 g)"),
        F("0705599011610", "Power Cakes Flapjack & Waffle Mix Buttermilk", 220, 15, 37, 2, null, "0.5 cup (63 g)"),
        F("0689544083016", "Total 0% Milkfat", 90, 18, 5, 0, "a", "170.0g"),
    )

    /** For Settings > Debug > Test barcodes: look these up live, without a camera. */
    val testBarcodes = listOf(
        "0811620021951" to "Core Power: Open Food Facts lists 99 g protein (label says 42); tests the check step",
        "0054800423347" to "Ben's brown rice: carbs look wrong in Open Food Facts",
        "3017624010701" to "Nutella: per-serving data, Nutri-Score E",
        "0038000138416" to "Pringles: Nutri-Score E",
        "0000000000017" to "Not in Open Food Facts",
        "0643843714507" to "Premier Protein: already saved, should skip the lookup",
    )

    private class Home(val name: String, val m: Macros)

    // two with fiber/sugar/sodium typed in, two without, so days show partial coverage
    private val home = listOf(
        Home("Chicken rice bowl", Macros(780, 58, 80, 18, fiber = 6, addedSugar = 2, sodium = 1100)),
        Home("Steak burrito bowl", Macros(1050, 52, 110, 40)),
        Home("Spaghetti and meat sauce", Macros(900, 45, 100, 30, fiber = 9, addedSugar = 6, sodium = 1300)),
        Home("Eggs and toast", Macros(520, 30, 40, 24)),
    )

    private val supplements = listOf("Creatine" to "5 g", "Vitamin D3" to "2,000 IU", "Fish oil" to "2 capsules")

    fun isEmpty(store: PlateStore) = store.foods().isEmpty() && store.day(store.today()).entries.isEmpty()

    fun seedIfEmpty(store: PlateStore) {
        if (isEmpty(store)) seed(store)
    }

    /** Overwrites goals, foods and the last 22 days. Older days and other files are left alone. */
    fun seed(store: PlateStore) {
        store.updateSettings { it.copy(goals = Goals(kcal = 3000, protein = 180), trackCarbsFat = false, trackMicros = true, supplements = emptyList()) }
        val supIds = supplements.map { (n, d) -> store.saveSupplement(null, n, d).id }
        store.foods().forEach { store.deleteFood(it.id) }
        val byName = mutableMapOf<String, String>()
        // names go through the same tidy-up a real scan does
        products.forEach { p -> byName[p.name] = store.saveFood(null, FoodNames.clean(p.name), p.macros, barcode = p.code, nutriScore = p.nutriScore).id }
        home.forEach { h -> byName[h.name] = store.saveFood(null, h.name, h.m).id }

        val rnd = Random(518)
        val today = store.today()
        for (back in 21 downTo 0) {
            val date = today.minusDays(back.toLong())
            store.day(date).entries.forEach { store.deleteEntry(date, it.id) }
            store.day(date).taken.forEach { store.toggleTaken(date, it) }
            // creatine nearly every day, vitamin D most days, fish oil about half; nothing checked yet today
            if (back > 0) {
                if (rnd.nextInt(10) < 9) store.toggleTaken(date, supIds[0])
                if (rnd.nextInt(10) < 7) store.toggleTaken(date, supIds[1])
                if (rnd.nextBoolean()) store.toggleTaken(date, supIds[2])
            }
            if (back in setOf(17, 9)) continue // two unlogged days, to test averages
            val meals = mutableListOf<Triple<String, Double, Int>>() // name, servings, hour
            // breakfast
            when (rnd.nextInt(3)) {
                0 -> { meals += Triple("Old Fashioned Oats", 2.0, 8); meals += Triple("Gold Standard 100% Whey Extreme Milk Chocolate", 1.0, 8) }
                1 -> { meals += Triple("Power Cakes Flapjack & Waffle Mix Buttermilk", 1.5, 9); meals += Triple("Organic Whole Milk", 1.0, 9) }
                else -> { meals += Triple("Eggs and toast", 1.0, 8); meals += Triple("No Calcium OJ", 1.0, 8) }
            }
            // lunch
            meals += Triple(listOf("Chicken rice bowl", "Steak burrito bowl", "Chunk Chicken Breast").random(rnd), 1.0, 13)
            if (meals.last().first == "Chunk Chicken Breast") meals += Triple("Plain Bagels", 1.0, 13)
            // snacks
            meals += Triple(listOf("Chocolate Chip Cookie Dough", "Chocolate Sea Salt RXBAR", "Total 0% Milkfat", "CHOCOLATE CHIP ENERGY BAR").random(rnd), 1.0, 16)
            if (rnd.nextBoolean()) meals += Triple("Creamy Peanut Butter", 1.0, 16)
            // dinner, skipped on part of today so the day reads as in progress
            if (back > 0) {
                meals += Triple(listOf("Spaghetti and meat sauce", "Grass Fed Ground Beef 80/20", "Chicken rice bowl").random(rnd), if (rnd.nextBoolean()) 1.5 else 1.0, 19)
                if (meals.last().first == "Grass Fed Ground Beef 80/20") meals += Triple("Barilla Linguine n.13", 1.5, 19)
                if (rnd.nextInt(3) > 0) meals += Triple("Premier Protein Vanilla Shake", 1.0, 21)
                if (rnd.nextInt(3) > 0) meals += Triple("Organic Whole Milk", 1.0, 21)
            }
            // most finished days get topped up toward the goals, so the week shows hits and misses
            if (back > 0 && rnd.nextInt(10) < 7) {
                fun total() = meals.fold(Macros.ZERO) { acc, (n, sv, _) ->
                    acc + (byName[n]?.let { store.food(it)?.perServing?.times(sv) } ?: Macros.ZERO)
                }
                val proteinShort = 180 - total().protein
                if (proteinShort > 0) meals += Triple("Gold Standard 100% Whey Extreme Milk Chocolate", ((proteinShort + 23) / 24).toDouble(), 22)
                val kcalShort = 2850 - total().kcal
                if (kcalShort > 0) meals += Triple("Creamy Peanut Butter", ((kcalShort + 189) / 190).coerceAtMost(4).toDouble(), 22)
            }
            for ((name, servings, hour) in meals) {
                val id = byName[name] ?: continue
                val food = store.food(id) ?: continue
                store.addEntryAt(date, LocalTime.of(hour, rnd.nextInt(60)), food.name, food.perServing, servings, food.id)
            }
        }
    }
}
