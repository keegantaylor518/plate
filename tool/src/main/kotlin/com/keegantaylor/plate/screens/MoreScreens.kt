package com.keegantaylor.plate.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.keegantaylor.plate.BuildInfo
import com.keegantaylor.plate.Plate
import com.keegantaylor.plate.debug.DebugScreen
import com.keegantaylor.plate.data.Goals
import com.keegantaylor.plate.data.PlateStore
import com.keegantaylor.plate.data.Target
import com.keegantaylor.plate.data.nutriScoreLabel
import com.keegantaylor.plate.data.search
import com.keegantaylor.plate.ui.Gap
import com.keegantaylor.plate.ui.Hero
import com.keegantaylor.plate.ui.Line
import com.keegantaylor.plate.ui.ListRow
import com.keegantaylor.plate.ui.PlateFrame
import com.keegantaylor.plate.ui.PlateScroll
import com.keegantaylor.plate.ui.back
import com.keegantaylor.plate.ui.macroDetail
import com.keegantaylor.plate.ui.macroLines
import com.keegantaylor.plate.ui.n
import com.keegantaylor.plate.ui.weekTitle
import com.keegantaylor.plate.ui.weekdayLabel
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.SimpleLightScreen
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightIcons
import java.time.LocalDate

// ---- Week ---------------------------------------------------------------------------------------

/** Monday to Sunday. The big number is the daily average over the days you logged. */
class WeekScreen(
    sealedActivity: SealedLightActivity,
    anyDay: LocalDate,
) : SimpleLightScreen<Unit>(sealedActivity) {

    private val store: PlateStore by lazy { Plate.store(lightContext.fileShare) }
    private var monday by mutableStateOf(PlateStore.weekStart(anyDay))

    @Composable
    override fun Content() {
        val revision by store.revision.collectAsState()
        val today = store.today()
        val week = remember(revision, monday) { store.week(monday) }
        val settings = remember(revision) { store.settings() }
        val avg = week.average
        val isCurrent = monday == PlateStore.weekStart(today)

        val prev = { monday = monday.minusWeeks(1) }
        val next = { if (!isCurrent) monday = monday.plusWeeks(1) }

        PlateFrame(
            title = weekTitle(monday, today),
            left = LightBarButton.LightIcon(LightIcons.BACK, onClick = prev, contentDescription = "Previous week"),
            right = if (isCurrent) null else LightBarButton.LightIcon(LightIcons.ARROW_RIGHT, onClick = next, contentDescription = "Next week"),
            bottom = listOf(LightBarButton.Text("DONE", onClick = { goBack(Unit) })),
            onSwipeLeft = next,
            onSwipeRight = prev,
        ) {
            PlateScroll {
                if (avg == null) {
                    Hero("—")
                    Line("Nothing logged this week.", lighten = true)
                } else {
                    Hero(n(avg.kcal), unit = "kcal")
                    val logged = week.loggedDays.size
                    Line("a day on average  ·  $logged of 7 days logged")
                    macroLines(avg, settings).forEach { Line(it) }
                    // today isn't over, so it doesn't count yet
                    val hits = week.loggedDays
                        .filter { LocalDate.parse(it.date).isBefore(today) }
                        .mapNotNull { Target.onTarget(it.total, settings.goals) }
                    if (hits.isNotEmpty()) {
                        Line("${hits.count { it }} of ${hits.size} ${if (hits.size == 1) "day" else "days"} on target")
                    }
                }
                if (settings.supplements.isNotEmpty()) {
                    Gap(1f)
                    settings.supplements.forEach { sup ->
                        val (taken, of) = week.takenDays(sup.id, today)
                        if (of > 0) Line("${sup.name}  ·  $taken of $of days", lighten = true)
                    }
                }
                Gap(1.5f)
                week.days.forEach { d ->
                    val date = LocalDate.parse(d.date)
                    val future = date.isAfter(today)
                    val empty = d.entries.isEmpty()
                    ListRow(
                        title = if (date == today) "Today" else weekdayLabel(date),
                        trailing = if (empty) "—" else n(d.total.kcal),
                        detail = if (empty) null else macroDetail(d.total, settings, includeKcal = false) +
                            if (Target.onTarget(d.total, settings.goals) == true) "  ·  on target" else "",
                        lighten = future || empty,
                        onClick = if (future) null else { { navigateTo({ DayScreen(it, date) }) } },
                    )
                }
            }
        }
    }
}

// ---- Settings ------------------------------------------------------------------------------------

class SettingsScreen(sealedActivity: SealedLightActivity) : SimpleLightScreen<Unit>(sealedActivity) {

    private val store: PlateStore by lazy { Plate.store(lightContext.fileShare) }

    private fun editGoal(title: String, unit: String, maxDigits: Int, current: Int?, apply: (Goals, Int?) -> Goals) {
        navigateTo({
            NumberEntryScreen(it, title, listOf(NumberField("v", title, unit, current, maxDigits)), action = "SAVE")
        }) { r ->
            val v = r.values["v"]?.takeIf { it > 0 } // 0 clears the goal
            store.updateSettings { s -> s.copy(goals = apply(s.goals, v)) }
        }
    }

    @Composable
    override fun Content() {
        val revision by store.revision.collectAsState()
        val s = remember(revision) { store.settings() }
        val foodCount = remember(revision) { store.foods().size }
        val g = s.goals
        fun show(v: Int?, unit: String) = v?.let { "${n(it)} $unit" } ?: "Not set"

        PlateFrame(title = "Settings", left = back { goBack(null) }) {
            PlateScroll {
                ListRow("Calorie goal", show(g.kcal, "kcal")) {
                    editGoal("Calorie goal", "kcal", 4, g.kcal) { goals, v -> goals.copy(kcal = v) }
                }
                ListRow("Protein goal", show(g.protein, "g")) {
                    editGoal("Protein goal", "g", 3, g.protein) { goals, v -> goals.copy(protein = v) }
                }
                ListRow("Carbs and fat", if (s.trackCarbsFat) "Tracked" else "Not tracked", trailing = if (s.trackCarbsFat) "ON" else "OFF") {
                    store.updateSettings { it.copy(trackCarbsFat = !it.trackCarbsFat) }
                }
                if (s.trackCarbsFat) {
                    ListRow("Carb goal", show(g.carbs, "g")) {
                        editGoal("Carb goal", "g", 3, g.carbs) { goals, v -> goals.copy(carbs = v) }
                    }
                    ListRow("Fat goal", show(g.fat, "g")) {
                        editGoal("Fat goal", "g", 3, g.fat) { goals, v -> goals.copy(fat = v) }
                    }
                }
                ListRow("Fiber, added sugar, sodium", if (s.trackMicros) "Tracked" else "Not tracked", trailing = if (s.trackMicros) "ON" else "OFF") {
                    store.updateSettings { it.copy(trackMicros = !it.trackMicros) }
                }
                ListRow("Supplements", when (s.supplements.size) { 0 -> "None"; 1 -> "1 supplement"; else -> "${s.supplements.size} supplements" }) {
                    navigateTo(::SupplementListScreen)
                }
                ListRow("Saved foods", if (foodCount == 1) "1 food" else "$foodCount foods") {
                    navigateTo(::FoodsScreen)
                }
                ListRow("About", "Version ${BuildInfo.VERSION}") { navigateTo(::AboutScreen) }
                ListRow("Debug", "Test barcodes, reseed") { navigateTo(::DebugScreen) } // debug-seed branch only
            }
        }
    }
}

// ---- Foods ---------------------------------------------------------------------------------------

class FoodsScreen(sealedActivity: SealedLightActivity) : SimpleLightScreen<Unit>(sealedActivity) {

    private val store: PlateStore by lazy { Plate.store(lightContext.fileShare) }
    private val search = FoodSearch()

    @Composable
    override fun Content() {
        val revision by store.revision.collectAsState()
        val all = remember(revision) { store.foods() }
        val foods = remember(all, search.query) { all.search(search.query) }
        val settings = remember(revision) { store.settings() }

        PlateFrame(
            title = "Saved foods",
            left = back { goBack(null) },
            right = if (all.isEmpty()) null else search.button(this),
            bottom = listOf(LightBarButton.Text("NEW FOOD", onClick = {
                navigateTo({
                    NumberEntryScreen(it, "New food", macroFields(null, store.settings()), action = "SAVE", name = "")
                }) { r -> if (r.name != null) store.saveFood(null, r.name, r.toMacros()) }
            })),
        ) {
            PlateScroll {
                search.Header(foods.size)
                if (all.isEmpty()) Line("No saved foods yet.", lighten = true)
                foods.forEach { f ->
                    ListRow(
                        title = f.name,
                        trailing = n(f.perServing.kcal),
                        detail = macroDetail(f.perServing, settings, includeKcal = false),
                        onClick = { navigateTo({ FoodScreen(it, f.id) }) },
                    )
                }
            }
        }
    }
}

class FoodScreen(sealedActivity: SealedLightActivity, private val foodId: String) : SimpleLightScreen<Unit>(sealedActivity) {

    private val store: PlateStore by lazy { Plate.store(lightContext.fileShare) }

    @Composable
    override fun Content() {
        val revision by store.revision.collectAsState()
        val food = remember(revision) { store.food(foodId) }
        val settings = remember(revision) { store.settings() }
        if (food == null) {
            LaunchedEffect(Unit) { goBack(null) }
            return
        }

        PlateFrame(
            title = food.name,
            left = back { goBack(null) },
            bottom = listOf(
                LightBarButton.LightIcon(LightIcons.TRASH, onClick = {
                    navigateTo({ ConfirmScreen(it, food.name, "Delete this saved food? Days you've already logged keep their numbers.") }) { ok ->
                        if (ok) {
                            store.deleteFood(food.id)
                            goBack(Unit)
                        }
                    }
                }, contentDescription = "Delete"),
                LightBarButton.Text("EDIT", onClick = {
                    navigateTo({
                        NumberEntryScreen(it, "Edit food", macroFields(food.perServing, settings), action = "SAVE", name = food.name)
                    }) { r -> store.saveFood(food.id, r.name ?: food.name, r.toMacros(food.perServing)) }
                }),
                null,
            ),
        ) {
            PlateScroll {
                Hero(n(food.perServing.kcal), unit = "kcal")
                macroLines(food.perServing, settings).forEach { Line(it) }
                Line("per serving", lighten = true)
                nutriScoreLabel(food.nutriScore)?.let { Line("Nutri-Score $it", lighten = true) }
                Gap(1.5f)
                Line(
                    when (food.uses) {
                        0 -> "Not logged yet."
                        1 -> "Logged once."
                        else -> "Logged ${food.uses} times."
                    },
                    lighten = true,
                )
            }
        }
    }
}

// ---- About ---------------------------------------------------------------------------------------

class AboutScreen(sealedActivity: SealedLightActivity) : SimpleLightScreen<Unit>(sealedActivity) {
    @Composable
    override fun Content() {
        PlateFrame(title = "About", left = back { goBack(null) }) {
            PlateScroll {
                Line("Plate ${BuildInfo.VERSION}")
                Gap(1f)
                Line("Calories and macros, typed in or scanned. No account, no tracking.")
                Gap(1f)
                Line("Scanning a barcode you haven't saved before sends that barcode number, and nothing else, to Open Food Facts (openfoodfacts.org) to look the product up. After that the food is saved with its barcode and scans stay on the phone.", lighten = true)
                Gap(1f)
                Line("Everything stays on this phone as plain files. Open the Tool Manager to browse them, export a CSV, or turn on backups for Plate in Settings > Backups > Sources.", lighten = true)
                Gap(1f)
                Line("Open source, MIT license.", lighten = true)
            }
        }
    }
}
