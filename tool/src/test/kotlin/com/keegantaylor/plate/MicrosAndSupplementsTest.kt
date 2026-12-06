package com.keegantaylor.plate

import com.keegantaylor.plate.data.Macros
import com.keegantaylor.plate.data.OpenFoodFacts
import com.keegantaylor.plate.data.OpenFoodFacts.Lookup
import com.keegantaylor.plate.data.PlateFiles
import com.keegantaylor.plate.data.PlateStore
import com.keegantaylor.plate.screens.NumberEntryResult
import com.keegantaylor.plate.screens.toMacros
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MicrosAndSupplementsTest {
    private val root = Files.createTempDirectory("plate").toFile()
    private val files = object : PlateFiles {
        override fun read(path: String) = File(root, path).takeIf { it.isFile }?.readText()
        override fun write(path: String, text: String) { File(root, path).apply { parentFile?.mkdirs() }.writeText(text) }
        override fun list(dir: String) = File(root, dir).listFiles()?.map { it.name }.orEmpty()
    }
    private val today = LocalDate.of(2026, 12, 5) // Saturday
    private fun store() = PlateStore(files, today = { today }, now = { LocalTime.NOON })

    @Test
    fun unknownMicrosStayUnknownAndKnownOnesAddUp() {
        val a = Macros(100, 10, fiber = 5, addedSugar = 2, sodium = 300)
        val b = Macros(200, 20) // a quick add without micros
        val sum = a + b
        assertEquals(5, sum.fiber)
        assertEquals(300, sum.sodium)
        assertNull((b + b).fiber)
        assertEquals(Macros(300, 30, fiber = 15, addedSugar = 6, sodium = 900), a.times(1.0) + a.times(2.0))
    }

    @Test
    fun dayKnowsHowManyEntriesHaveMicros() {
        val s = store()
        s.addEntry(today, "Oats", Macros(150, 5, fiber = 4, addedSugar = 1, sodium = 0))
        s.addEntry(today, "Quick add", Macros(500, 30))
        val day = s.day(today)
        assertEquals(1, day.microsKnown)
        assertEquals(4, day.total.fiber)
    }

    @Test
    fun openFoodFactsMicrosWithSodiumInMilligrams() {
        val body = """{"status":1,"product":{"product_name":"Crisps","nutriments":{"energy-kcal_serving":152,"proteins_serving":1,
            "fiber_serving":0.9,"added-sugars_serving":0.4,"sodium_serving":0.148}}}"""
        val m = (OpenFoodFacts.parse(body) as Lookup.Found).perServing
        assertEquals(1, m.fiber)
        assertEquals(0, m.addedSugar)
        assertEquals(148, m.sodium)
        val noMicros = """{"status":1,"product":{"product_name":"Bar","nutriments":{"energy-kcal_serving":200,"proteins_serving":20}}}"""
        assertNull((OpenFoodFacts.parse(noMicros) as Lookup.Found).perServing.sodium)
    }

    @Test
    fun clearingAMicroOnThePadMakesItUnknownButHiddenOnesAreKept() {
        val old = Macros(100, 10, 5, 2, fiber = 3, addedSugar = 8, sodium = 200)
        // fiber shown and cleared; added sugar/sodium not on the pad
        val r = NumberEntryResult(mapOf("kcal" to 120, "protein" to 12), setOf("kcal", "protein", "fiber"), null, false)
        val m = r.toMacros(old)
        assertNull(m.fiber)
        assertEquals(8, m.addedSugar)
        assertEquals(200, m.sodium)
        assertEquals(5, m.carbs)
    }

    @Test
    fun supplementsChecklistAndWeek() {
        val s = store()
        val creatine = s.saveSupplement(null, "Creatine", "5 g")
        val d3 = s.saveSupplement(null, "Vitamin D", " ")
        assertNull(d3.dose)
        s.toggleTaken(today, creatine.id)
        s.toggleTaken(today.minusDays(1), creatine.id)
        s.toggleTaken(today.minusDays(2), creatine.id)
        s.toggleTaken(today.minusDays(2), creatine.id) // unchecked again
        val week = store().week(today)
        assertEquals(2 to 6, week.takenDays(creatine.id, today)) // Mon-Sat so far
        s.saveSupplement(creatine.id, "Creatine monohydrate", "5 g")
        assertEquals(listOf("Creatine monohydrate", "Vitamin D"), store().settings().supplements.map { it.name })
        s.deleteSupplement(d3.id)
        assertEquals(1, store().settings().supplements.size)
    }

    @Test
    fun olderFilesWithoutTheNewFieldsStillLoad() {
        File(root, "data").mkdirs()
        File(root, "data/settings.json").writeText("""{"goals":{"kcal":3000},"trackCarbsFat":true}""")
        File(root, "log").mkdirs()
        File(root, "log/2026-12-05.json").writeText("""{"date":"2026-12-05","entries":[{"id":"a","time":"08:00","name":"Oats","perServing":{"kcal":150,"protein":5}}]}""")
        val s = store()
        assertEquals(false, s.settings().trackMicros)
        assertEquals(emptyList(), s.settings().supplements)
        assertNull(s.day(today).total.fiber)
        assertEquals(emptyList(), s.day(today).taken)
    }

    @Test
    fun dayWarningsOnlyNearOrPastThresholds() {
        val w = { m: Macros, partial: Boolean, done: Boolean -> com.keegantaylor.plate.ui.microWarnings(m, partial, done) }
        // nothing known, or comfortably inside every threshold: nothing to say
        assertEquals(emptyList(), w(Macros(2000, 150), false, true))
        assertEquals(emptyList(), w(Macros(2000, 150, fiber = 30, addedSugar = 20, sodium = 1500), false, true))
        // close (90%+) and over
        assertEquals(
            listOf("2,100 mg sodium, close to the 2,300 mg limit", "52 g added sugar, over the 50 g limit"),
            w(Macros(2000, 150, fiber = 30, addedSugar = 52, sodium = 2100), false, true),
        )
        // partial totals for limits can only grow
        assertEquals(listOf("At least 2,640 mg sodium, over the 2,300 mg limit"), w(Macros(2000, 150, sodium = 2640), true, true))
        // fiber: under the minimum, only once the day is done, and "logged" when partial
        assertEquals(listOf("12 g fiber, under the 28 g minimum"), w(Macros(2000, 150, fiber = 12), false, true))
        assertEquals(listOf("12 g fiber logged, under the 28 g minimum"), w(Macros(2000, 150, fiber = 12), true, true))
        assertEquals(emptyList(), w(Macros(2000, 150, fiber = 12), false, false))
    }

    @Test
    fun nothingKnownMeansNoMicrosLine() {
        val st = com.keegantaylor.plate.data.Settings(trackMicros = true)
        assertEquals(listOf("90 g protein"), com.keegantaylor.plate.ui.macroLines(Macros(500, 90), st))
        assertEquals(2, com.keegantaylor.plate.ui.macroLines(Macros(500, 90, fiber = 3), st).size)
        assertEquals(1, com.keegantaylor.plate.ui.macroLines(Macros(500, 90, fiber = 3), st, includeMicros = false).size)
    }
}
