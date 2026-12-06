package com.keegantaylor.plate

import com.keegantaylor.plate.data.Macros
import com.keegantaylor.plate.data.PlateFiles
import com.keegantaylor.plate.data.PlateStore
import com.keegantaylor.plate.data.Servings
import com.keegantaylor.plate.data.search
import com.keegantaylor.plate.ui.kcalStatus
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class DirFiles(private val root: File) : PlateFiles {
    override fun read(path: String) = File(root, path).takeIf { it.isFile }?.readText()
    override fun write(path: String, text: String) {
        File(root, path).apply { parentFile?.mkdirs() }.writeText(text)
    }
    override fun list(dir: String) = File(root, dir).listFiles()?.filter { it.isFile }?.map { it.name }.orEmpty()
}

class PlateStoreTest {
    private val root = Files.createTempDirectory("plate").toFile()
    private val day = LocalDate.of(2026, 12, 5) // a Saturday
    private var time = LocalTime.of(8, 0)
    private var millis = 1_000L
    private fun store() = PlateStore(DirFiles(root), clock = { millis++ }, today = { day }, now = { time })

    @Test
    fun totalsAddUpAcrossEntriesAndServings() {
        val s = store()
        s.addEntry(day, "Oats + whey", Macros(520, 42, 60, 12))
        time = LocalTime.of(13, 0)
        s.addEntry(day, "Chicken bowl", Macros(650, 55, 70, 15), servings = 1.5)
        val total = s.day(day).total
        assertEquals(520 + 975, total.kcal)
        assertEquals(42 + 83, total.protein) // 55 * 1.5 = 82.5 -> 83
    }

    @Test
    fun entriesSurviveARestartAndStaySortedByTime() {
        val a = store()
        time = LocalTime.of(19, 30); a.addEntry(day, "Dinner", Macros(800, 50))
        time = LocalTime.of(7, 15); a.addEntry(day, "Breakfast", Macros(400, 30))
        val b = store()
        assertEquals(listOf("Breakfast", "Dinner"), b.day(day).entries.map { it.name })
        assertTrue(File(root, "log/2026-12-05.json").isFile)
    }

    @Test
    fun loggingAFoodBumpsItToTheTopOfTheList() {
        val s = store()
        val rice = s.saveFood(null, "Rice", Macros(200, 4))
        val shake = s.saveFood(null, "Shake", Macros(300, 50))
        s.addEntry(day, shake.name, shake.perServing, foodId = shake.id)
        s.addEntry(day, shake.name, shake.perServing, foodId = shake.id)
        s.addEntry(day, rice.name, rice.perServing, foodId = rice.id)
        assertEquals(listOf("Shake", "Rice"), s.foods().map { it.name })
        assertEquals(2, s.food(shake.id)!!.uses)
    }

    @Test
    fun editingAFoodDoesNotRewriteDaysAlreadyLogged() {
        val s = store()
        val f = s.saveFood(null, "Bar", Macros(200, 20))
        s.addEntry(day, f.name, f.perServing, foodId = f.id)
        s.saveFood(f.id, "Bar", Macros(250, 25))
        assertEquals(200, s.day(day).total.kcal)
    }

    @Test
    fun weekAverageIgnoresDaysWithNothingLogged() {
        val s = store()
        s.addEntry(day, "a", Macros(3000, 180))
        s.addEntry(day.minusDays(1), "b", Macros(2000, 120))
        val week = store().week(day)
        assertEquals(LocalDate.of(2026, 11, 30), LocalDate.parse(week.days.first().date)) // Monday
        assertEquals(7, week.days.size)
        assertEquals(2, week.loggedDays.size)
        assertEquals(Macros(2500, 150), week.average)
    }

    @Test
    fun anUnreadableFileIsSetAsideNotOverwritten() {
        File(root, "data").mkdirs()
        File(root, "data/foods.json").writeText("{ not json")
        val s = store()
        assertEquals(emptyList(), s.foods())
        assertTrue(root.resolve("data").list()!!.any { it.startsWith("foods.json.unreadable-") })
    }

    @Test
    fun csvExportHasOneRowPerEntryAndQuotesCommas() {
        val s = store()
        s.addEntry(day.minusDays(2), "Eggs, toast", Macros(450, 28, 30, 22))
        s.addEntry(day, "Shake", Macros(300, 50), servings = 2.0)
        val lines = s.exportCsv().trim().lines()
        assertEquals("date,time,name,servings,kcal,protein_g,carbs_g,fat_g,fiber_g,added_sugar_g,sodium_mg", lines[0])
        assertEquals("2026-12-03,08:00,\"Eggs, toast\",1,450,28,30,22,,,", lines[1])
        assertEquals("2026-12-05,08:00,Shake,2,600,100,0,0,,,", lines[2])
    }

    @Test
    fun deletingAndUpdatingEntries() {
        val s = store()
        val e = s.addEntry(day, "x", Macros(100, 10))
        s.updateEntry(day, e.copy(servings = 3.0))
        assertEquals(300, s.day(day).total.kcal)
        s.deleteEntry(day, e.id)
        assertNull(s.entry(day, e.id))
        assertEquals(0, store().day(day).total.kcal)
    }

    @Test
    fun goalsPersist() {
        store().updateSettings { it.copy(goals = it.goals.copy(kcal = 3000, protein = 180), trackCarbsFat = true) }
        val s = store().settings()
        assertEquals(3000, s.goals.kcal)
        assertEquals(true, s.trackCarbsFat)
    }

    @Test
    fun servingsStepAndLabels() {
        assertEquals(0.5, Servings.down(0.5))
        assertEquals(1.5, Servings.up(1.0))
        assertEquals("1 serving", Servings.label(1.0))
        assertEquals("2.5 servings", Servings.label(2.5))
    }

    @Test
    fun statusLine() {
        assertEquals("kcal eaten", kcalStatus(1840, null))
        assertEquals("kcal  ·  1,160 left of 3,000", kcalStatus(1840, 3000))
        assertEquals("kcal  ·  160 over 3,000", kcalStatus(3160, 3000))
    }
}

class FoodSearchTest {
    private fun food(name: String) = com.keegantaylor.plate.data.Food(name, name, Macros(100, 10))
    private val foods = listOf(food("Oats + whey"), food("Chicken rice bowl"), food("Protein shake"), food("Rice cakes"))

    @Test
    fun everyWordMustMatchInAnyOrderIgnoringCase() {
        assertEquals(listOf("Oats + whey"), foods.search("WHEY oat").map { it.name })
        assertEquals(listOf("Chicken rice bowl", "Rice cakes"), foods.search("rice").map { it.name })
        assertEquals(emptyList(), foods.search("rice shake"))
        assertEquals(foods, foods.search("   "))
    }
}

class TargetTest {
    private val goals = com.keegantaylor.plate.data.Goals(kcal = 3000, protein = 180)

    @Test
    fun withinTenPercentAndProteinMet() {
        val t = com.keegantaylor.plate.data.Target
        assertEquals(true, t.onTarget(Macros(2700, 180), goals))
        assertEquals(true, t.onTarget(Macros(3300, 200), goals))
        assertEquals(false, t.onTarget(Macros(2699, 200), goals)) // too low
        assertEquals(false, t.onTarget(Macros(3000, 179), goals)) // protein short
        assertEquals(true, t.onTarget(Macros(1200, 180), com.keegantaylor.plate.data.Goals(protein = 180)))
        assertNull(t.onTarget(Macros(3000, 180), com.keegantaylor.plate.data.Goals()))
    }

    @Test
    fun nutriScoreLabels() {
        assertEquals("B", com.keegantaylor.plate.data.nutriScoreLabel("b"))
        assertNull(com.keegantaylor.plate.data.nutriScoreLabel("unknown"))
        assertNull(com.keegantaylor.plate.data.nutriScoreLabel("not-applicable"))
        assertNull(com.keegantaylor.plate.data.nutriScoreLabel(null))
    }
}
