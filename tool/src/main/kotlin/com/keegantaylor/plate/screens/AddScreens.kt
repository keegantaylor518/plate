package com.keegantaylor.plate.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.keegantaylor.plate.Plate
import com.keegantaylor.plate.data.Macros
import com.keegantaylor.plate.data.PlateStore
import com.keegantaylor.plate.data.Servings
import com.keegantaylor.plate.data.Settings
import com.keegantaylor.plate.data.search
import com.keegantaylor.plate.data.nutriScoreLabel
import com.keegantaylor.plate.ui.Gap
import com.keegantaylor.plate.ui.Hero
import com.keegantaylor.plate.ui.Line
import com.keegantaylor.plate.ui.ListRow
import com.keegantaylor.plate.ui.PlateFrame
import com.keegantaylor.plate.ui.PlateScroll
import com.keegantaylor.plate.ui.back
import com.keegantaylor.plate.ui.clock
import com.keegantaylor.plate.ui.dayTitle
import com.keegantaylor.plate.ui.macroDetail
import com.keegantaylor.plate.ui.macroLines
import com.keegantaylor.plate.ui.n
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.SimpleLightScreen
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.thelightphone.sdk.ui.lightClickable
import java.time.LocalDate

// ---- shared helpers ------------------------------------------------------------------------------

/**
 * Number fields for a food's values. Carbs and fat, and fiber/added sugar/sodium, appear when tracked;
 * [all] shows everything (the check-label screen, since a label has it all).
 */
internal fun macroFields(m: Macros?, settings: Settings, all: Boolean = false): List<NumberField> = buildList {
    add(NumberField("kcal", "Calories", "kcal", m?.kcal, maxDigits = 4))
    add(NumberField("protein", "Protein", "g", m?.protein))
    if (all || settings.trackCarbsFat) {
        add(NumberField("carbs", "Carbs", "g", m?.carbs))
        add(NumberField("fat", "Fat", "g", m?.fat))
    }
    if (all || settings.trackMicros) {
        add(NumberField("fiber", "Fiber", "g", m?.fiber, optional = true))
        add(NumberField("addedSugar", "Added sugar", "g", m?.addedSugar, optional = true))
        add(NumberField("sodium", "Sodium", "mg", m?.sodium, maxDigits = 4, optional = true))
    }
}

/** Read the pad's values back. Anything that wasn't on the pad keeps its previous value. */
internal fun NumberEntryResult.toMacros(previous: Macros? = null): Macros {
    fun opt(key: String, old: Int?) = if (key in shown) values[key] else old
    return Macros(
        kcal = values["kcal"] ?: 0,
        protein = values["protein"] ?: 0,
        carbs = values["carbs"] ?: previous?.carbs ?: 0,
        fat = values["fat"] ?: previous?.fat ?: 0,
        fiber = opt("fiber", previous?.fiber),
        addedSugar = opt("addedSugar", previous?.addedSugar),
        sodium = opt("sodium", previous?.sodium),
    )
}

internal const val QUICK_ADD_NAME = "Quick add"

/** − 1 serving + */
@Composable
internal fun ServingsStepper(servings: Double, onChange: (Double) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(end = 1f.gridUnitsAsDp()),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LightText(
            "−",
            variant = LightTextVariant.Subtitle,
            lighten = servings <= Servings.MIN,
            modifier = Modifier.lightClickable { onChange(Servings.down(servings)) }.padding(horizontal = 1.5f.gridUnitsAsDp()),
        )
        LightText(Servings.label(servings), variant = LightTextVariant.Copy)
        LightText(
            "+",
            variant = LightTextVariant.Subtitle,
            lighten = servings >= Servings.MAX,
            modifier = Modifier.lightClickable { onChange(Servings.up(servings)) }.padding(horizontal = 1.5f.gridUnitsAsDp()),
        )
    }
}

// ---- Add: saved foods, most-used first, plus quick add ----------------------------------------

class AddScreen(
    sealedActivity: SealedLightActivity,
    private val date: LocalDate,
) : SimpleLightScreen<Unit>(sealedActivity) {

    private val store: PlateStore by lazy { Plate.store(lightContext.fileShare) }
    private var scanned by mutableStateOf<String?>(null)
    private val search = FoodSearch()

    private fun quickAdd() {
        val settings = store.settings()
        navigateTo({
            NumberEntryScreen(it, "Quick add", macroFields(null, settings), action = "LOG", allowSaveFood = true)
        }) { r ->
            val m = r.toMacros()
            if (r.saveAsFood && r.name != null) {
                val food = store.saveFood(null, r.name, m)
                store.addEntry(date, food.name, m, foodId = food.id)
            } else {
                store.addEntry(date, QUICK_ADD_NAME, m)
            }
            goBack(Unit)
        }
    }

    @Composable
    override fun Content() {
        val revision by store.revision.collectAsState()
        val all = remember(revision) { store.foods() }
        val foods = remember(all, search.query) { all.search(search.query) }
        val settings = remember(revision) { store.settings() }
        val today = store.today()

        // a saved food with this barcode logs like any saved food; a new one gets looked up
        LaunchedEffect(scanned) {
            val code = scanned ?: return@LaunchedEffect
            scanned = null
            val known = store.foodByBarcode(code)
            if (known != null) navigateTo({ ServingsScreen(it, date, known.id) }) { goBack(Unit) }
            else navigateTo({ LookupScreen(it, date, code) }) { goBack(Unit) }
        }

        PlateFrame(
            title = if (date == today) "Add" else "Add to ${dayTitle(date, today)}",
            left = back { goBack(null) },
            right = if (all.isEmpty()) null else search.button(this),
            bottom = listOf(
                LightBarButton.LightIcon(LightIcons.CAMERA, onClick = { navigateTo(::ScanScreen) { scanned = it } }, contentDescription = "Scan a barcode"),
                LightBarButton.Text("QUICK ADD", onClick = ::quickAdd),
                null,
            ),
        ) {
            PlateScroll {
                search.Header(foods.size)
                if (all.isEmpty()) {
                    Line("No saved foods yet.", lighten = true)
                    Gap(0.5f)
                    Line("Scan a package, or quick add the numbers and tap the star to keep them as a food. Next time it's one tap.", lighten = true)
                } else {
                    foods.forEach { f ->
                        ListRow(
                            title = f.name,
                            trailing = n(f.perServing.kcal),
                            detail = macroDetail(f.perServing, settings, includeKcal = false),
                            onClick = { navigateTo({ ServingsScreen(it, date, f.id) }) { goBack(Unit) } },
                        )
                    }
                }
            }
        }
    }
}

// ---- Servings: confirm a saved food before logging it ------------------------------------------

class ServingsScreen(
    sealedActivity: SealedLightActivity,
    private val date: LocalDate,
    private val foodId: String,
) : SimpleLightScreen<Unit>(sealedActivity) {

    // on the screen, so it survives a trip to Edit food
    private var servings by mutableDoubleStateOf(1.0)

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
        val total = food.perServing.times(servings)

        PlateFrame(
            title = food.name,
            left = back { goBack(null) },
            right = LightBarButton.LightIcon(LightIcons.PENCIL, onClick = { editFood(food.id) }, contentDescription = "Edit food"),
            bottom = listOf(LightBarButton.Text("LOG", onClick = {
                store.addEntry(date, food.name, food.perServing, servings, food.id)
                goBack(Unit)
            })),
        ) {
            PlateScroll {
                Hero(n(total.kcal), unit = "kcal")
                macroLines(total, settings).forEach { Line(it) }
                nutriScoreLabel(food.nutriScore)?.let { Line("Nutri-Score $it", lighten = true) }
                Gap(2f)
                ServingsStepper(servings) { servings = it }
            }
        }
    }

    private fun editFood(id: String) {
        val food = store.food(id) ?: return
        navigateTo({
            NumberEntryScreen(it, "Edit food", macroFields(food.perServing, store.settings()), action = "SAVE", name = food.name)
        }) { r -> store.saveFood(food.id, r.name ?: food.name, r.toMacros(food.perServing)) }
    }
}

// ---- Entry: one logged item ---------------------------------------------------------------------

class EntryScreen(
    sealedActivity: SealedLightActivity,
    private val date: LocalDate,
    private val entryId: String,
) : SimpleLightScreen<Unit>(sealedActivity) {

    private val store: PlateStore by lazy { Plate.store(lightContext.fileShare) }

    @Composable
    override fun Content() {
        val revision by store.revision.collectAsState()
        val entry = remember(revision) { store.entry(date, entryId) }
        val settings = remember(revision) { store.settings() }
        if (entry == null) {
            LaunchedEffect(Unit) { goBack(null) }
            return
        }
        val total = entry.total
        val today = store.today()

        PlateFrame(
            title = entry.name,
            left = back { goBack(null) },
            bottom = listOf(
                LightBarButton.LightIcon(LightIcons.TRASH, onClick = {
                    navigateTo({ ConfirmScreen(it, entry.name, "Remove this entry?") }) { ok ->
                        if (ok) {
                            store.deleteEntry(date, entry.id)
                            goBack(Unit)
                        }
                    }
                }, contentDescription = "Remove"),
                LightBarButton.Text("EDIT", onClick = {
                    navigateTo({
                        NumberEntryScreen(it, "Edit entry", macroFields(entry.perServing, settings), action = "SAVE", name = entry.name)
                    }) { r ->
                        store.updateEntry(date, entry.copy(name = r.name ?: entry.name, perServing = r.toMacros(entry.perServing)))
                    }
                }),
                null,
            ),
        ) {
            PlateScroll {
                Hero(n(total.kcal), unit = "kcal")
                macroLines(total, settings).forEach { Line(it) }
                val score = entry.foodId?.let { store.food(it)?.nutriScore }?.let(::nutriScoreLabel)
                Line("${dayTitle(date, today)} at ${clock(entry.time)}" + (score?.let { "  ·  Nutri-Score $it" } ?: ""), lighten = true)
                Gap(2f)
                ServingsStepper(entry.servings) { store.updateEntry(date, entry.copy(servings = it)) }
                if (entry.servings != 1.0) {
                    Gap(0.5f)
                    Line("Per serving: " + macroDetail(entry.perServing, settings), lighten = true)
                }
            }
        }
    }
}

// ---- Confirm ----------------------------------------------------------------------------------

class ConfirmScreen(
    sealedActivity: SealedLightActivity,
    private val title: String,
    private val question: String,
) : SimpleLightScreen<Boolean>(sealedActivity) {
    @Composable
    override fun Content() {
        PlateFrame(
            title = title,
            left = back { goBack(false) },
            bottom = listOf(LightBarButton.Text("CONFIRM", onClick = { goBack(true) })),
        ) {
            PlateScroll {
                Gap(4f)
                Line(question)
            }
        }
    }
}
