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
        val a = Macros(100, 10, fiber = 5, sugar = 2, sodium = 300)
        val b = Macros(200, 20) // a quick add without micros
        val sum = a + b
        assertEquals(5, sum.fiber)
        assertEquals(300, sum.sodium)
        assertNull((b + b).fiber)
        assertEquals(Macros(300, 30, fiber = 15, sugar = 6, sodium = 900), a.times(1.0) + a.times(2.0))
    }

    @Test
    fun dayKnowsHowManyEntriesHaveMicros() {
        val s = store()
        s.addEntry(today, "Oats", Macros(150, 5, fiber = 4, sugar = 1, sodium = 0))
        s.addEntry(today, "Quick add", Macros(500, 30))
        val day = s.day(today)
        assertEquals(1, day.microsKnown)
        assertEquals(4, day.total.fiber)
    }

    @Test
    fun openFoodFactsMicrosWithSodiumInMilligrams() {
        val body = """{"status":1,"product":{"product_name":"Crisps","nutriments":{"energy-kcal_serving":152,"proteins_serving":1,
            "fiber_serving":0.9,"sugars_serving":0.4,"sodium_serving":0.148}}}"""
        val m = (OpenFoodFacts.parse(body) as Lookup.Found).perServing
        assertEquals(1, m.fiber)
        assertEquals(0, m.sugar)
        assertEquals(148, m.sodium)
        val noMicros = """{"status":1,"product":{"product_name":"Bar","nutriments":{"energy-kcal_serving":200,"proteins_serving":20}}}"""
        assertNull((OpenFoodFacts.parse(noMicros) as Lookup.Found).perServing.sodium)
    }

    @Test
    fun clearingAMicroOnThePadMakesItUnknownButHiddenOnesAreKept() {
        val old = Macros(100, 10, 5, 2, fiber = 3, sugar = 8, sodium = 200)
        // fiber shown and cleared; sugar/sodium not on the pad
        val r = NumberEntryResult(mapOf("kcal" to 120, "protein" to 12), setOf("kcal", "protein", "fiber"), null, false)
        val m = r.toMacros(old)
        assertNull(m.fiber)
        assertEquals(8, m.sugar)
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
    fun sodiumOnlyShowsWhenOverTheLimit() {
        assertNull(com.keegantaylor.plate.ui.sodiumWarning(null, partial = false))
        assertNull(com.keegantaylor.plate.ui.sodiumWarning(2300, partial = false))
        assertEquals("2,640 mg sodium, over the 2,300 mg daily limit", com.keegantaylor.plate.ui.sodiumWarning(2640, partial = false))
        assertEquals("At least 2,640 mg sodium, over the 2,300 mg daily limit", com.keegantaylor.plate.ui.sodiumWarning(2640, partial = true))
    }

    @Test
    fun nothingKnownMeansNoMicrosLine() {
        val st = com.keegantaylor.plate.data.Settings(trackMicros = true)
        assertEquals(listOf("90 g protein"), com.keegantaylor.plate.ui.macroLines(Macros(500, 90), st))
        assertEquals(2, com.keegantaylor.plate.ui.macroLines(Macros(500, 90, fiber = 3), st).size)
        assertEquals(1, com.keegantaylor.plate.ui.macroLines(Macros(500, 90, fiber = 3), st, includeMicros = false).size)
    }
}
