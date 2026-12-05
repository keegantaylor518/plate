package com.keegantaylor.plate.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import com.keegantaylor.plate.Plate
import com.keegantaylor.plate.data.PlateStore
import com.keegantaylor.plate.data.Supplement
import com.keegantaylor.plate.ui.Gap
import com.keegantaylor.plate.ui.Line
import com.keegantaylor.plate.ui.ListRow
import com.keegantaylor.plate.ui.PlateFrame
import com.keegantaylor.plate.ui.PlateScroll
import com.keegantaylor.plate.ui.back
import com.keegantaylor.plate.ui.dayTitle
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.SimpleLightScreen
import com.thelightphone.sdk.textentry.LightTextEditResult
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightIcon
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.thelightphone.sdk.ui.lightClickable
import java.time.LocalDate

// ---- the day's checklist ----------------------------------------------------------------------

/** One tap checks a supplement off for the day; another tap unchecks it. */
class SupplementsScreen(
    sealedActivity: SealedLightActivity,
    private val date: LocalDate,
) : SimpleLightScreen<Unit>(sealedActivity) {

    private val store: PlateStore by lazy { Plate.store(lightContext.fileShare) }

    @Composable
    override fun Content() {
        val revision by store.revision.collectAsState()
        val list = remember(revision) { store.settings().supplements }
        val taken = remember(revision) { store.day(date).taken }
        val today = store.today()

        PlateFrame(
            title = if (date == today) "Supplements" else "Supplements, ${dayTitle(date, today)}",
            left = back { goBack(null) },
            bottom = listOf(LightBarButton.Text("DONE", onClick = { goBack(Unit) })),
        ) {
            PlateScroll {
                list.forEach { s ->
                    CheckRow(s, checked = s.id in taken) { store.toggleTaken(date, s.id) }
                }
            }
        }
    }
}

@Composable
private fun CheckRow(s: Supplement, checked: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .lightClickable(onClick = onClick)
            .padding(end = 1f.gridUnitsAsDp(), bottom = 1f.gridUnitsAsDp()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LightIcon(
            if (checked) LightIcons.SELECT_ON else LightIcons.SELECT_OFF,
            size = 1.5f,
            contentDescription = if (checked) "Taken" else "Not taken",
        )
        Column(Modifier.padding(start = 1f.gridUnitsAsDp()).weight(1f)) {
            LightText(s.name, variant = LightTextVariant.Copy, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (s.dose != null) LightText(s.dose, variant = LightTextVariant.Detail, lighten = true)
        }
    }
}

// ---- managing the list (Settings) ---------------------------------------------------------------

class SupplementListScreen(sealedActivity: SealedLightActivity) : SimpleLightScreen<Unit>(sealedActivity) {

    private val store: PlateStore by lazy { Plate.store(lightContext.fileShare) }

    @Composable
    override fun Content() {
        val revision by store.revision.collectAsState()
        val list = remember(revision) { store.settings().supplements }

        PlateFrame(
            title = "Supplements",
            left = back { goBack(null) },
            bottom = listOf(LightBarButton.Text("ADD", onClick = { editSupplement(this, store, null) })),
        ) {
            PlateScroll {
                if (list.isEmpty()) {
                    Line("No supplements yet.", lighten = true)
                    Gap(0.5f)
                    Line("Add what you take every day. The day page then shows a checklist to tick off. Anything with calories, like protein powder, belongs in saved foods instead.", lighten = true)
                }
                list.forEach { s ->
                    ListRow(s.name, s.dose) { navigateTo({ SupplementScreen(it, s.id) }) }
                }
            }
        }
    }
}

class SupplementScreen(sealedActivity: SealedLightActivity, private val id: String) : SimpleLightScreen<Unit>(sealedActivity) {

    private val store: PlateStore by lazy { Plate.store(lightContext.fileShare) }

    @Composable
    override fun Content() {
        val revision by store.revision.collectAsState()
        val s = remember(revision) { store.settings().supplements.firstOrNull { it.id == id } }
        if (s == null) {
            LaunchedEffect(Unit) { goBack(null) }
            return
        }
        val week = remember(revision) { store.week(store.today()) }
        val (taken, of) = week.takenDays(s.id, store.today())

        PlateFrame(
            title = s.name,
            left = back { goBack(null) },
            bottom = listOf(
                LightBarButton.LightIcon(LightIcons.TRASH, onClick = {
                    navigateTo({ ConfirmScreen(it, s.name, "Remove from your supplements? Days you checked it off keep the record.") }) { ok ->
                        if (ok) {
                            store.deleteSupplement(s.id)
                            goBack(Unit)
                        }
                    }
                }, contentDescription = "Remove"),
                LightBarButton.Text("EDIT", onClick = { editSupplement(this, store, s) }),
                null,
            ),
        ) {
            PlateScroll {
                Line(s.dose ?: "No dose noted", lighten = s.dose == null)
                Gap(1f)
                Line("Taken $taken of $of days this week", lighten = true)
            }
        }
    }
}

/** Name first, then an optional dose, both with the keyboard. */
private fun editSupplement(screen: SimpleLightScreen<*>, store: PlateStore, existing: Supplement?) {
    screen.editText(title = "Supplement", text = existing?.name.orEmpty(), singleLine = true, submitLabel = "NEXT") { r ->
        val name = (r as? LightTextEditResult.Submitted)?.text?.trim()?.takeIf { it.isNotEmpty() } ?: return@editText
        screen.editText(title = "Dose (optional)", text = existing?.dose.orEmpty(), singleLine = true, submitLabel = "SAVE") { d ->
            val dose = (d as? LightTextEditResult.Submitted)?.text?.trim()
            // backing out of the dose keeps what was there
            store.saveSupplement(existing?.id, name, if (d is LightTextEditResult.Submitted) dose else existing?.dose)
        }
    }
}
