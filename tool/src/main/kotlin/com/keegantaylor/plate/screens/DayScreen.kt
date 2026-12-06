package com.keegantaylor.plate.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.keegantaylor.plate.Plate
import com.keegantaylor.plate.data.PlateStore
import com.keegantaylor.plate.ui.Gap
import com.keegantaylor.plate.ui.Hero
import com.keegantaylor.plate.ui.Line
import com.keegantaylor.plate.ui.ListRow
import com.keegantaylor.plate.ui.PlateFrame
import com.keegantaylor.plate.ui.PlateScroll
import com.keegantaylor.plate.ui.clock
import com.keegantaylor.plate.ui.dayTitle
import com.keegantaylor.plate.ui.kcalStatus
import com.keegantaylor.plate.ui.macroDetail
import com.keegantaylor.plate.ui.macroLines
import com.keegantaylor.plate.ui.n
import com.keegantaylor.plate.ui.microWarnings
import com.thelightphone.sdk.InitialScreen
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.SimpleLightScreen
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightIcons
import java.time.LocalDate

/**
 * One day: what you've eaten as a big number, protein (and carbs/fat if tracked) under it,
 * then the day's entries. Arrows or a swipe move between days; you can't page past today.
 */
abstract class DayScreenBase(
    sealedActivity: SealedLightActivity,
    private val startDate: LocalDate?,
) : SimpleLightScreen<Unit>(sealedActivity) {

    private val store: PlateStore by lazy { Plate.store(lightContext.fileShare) }
    // null means "today", so the screen follows the clock past midnight
    private var date by mutableStateOf<LocalDate?>(startDate)

    @Composable
    override fun Content() {
        val revision by store.revision.collectAsState()
        val today = store.today()
        val shown = date ?: today
        val log = remember(revision, shown) { store.day(shown) }
        val settings = remember(revision) { store.settings() }
        val total = log.total
        val isToday = shown == today

        val prev = { date = shown.minusDays(1) }
        val next = {
            if (!isToday) date = shown.plusDays(1).takeIf { it != today }
        }

        PlateFrame(
            title = dayTitle(shown, today),
            left = LightBarButton.LightIcon(LightIcons.BACK, onClick = prev, contentDescription = "Previous day"),
            right = if (isToday) null else LightBarButton.LightIcon(LightIcons.ARROW_RIGHT, onClick = next, contentDescription = "Next day"),
            bottom = listOf(
                LightBarButton.LightIcon(LightIcons.SETTINGS, onClick = { navigateTo(::SettingsScreen) }, contentDescription = "Settings"),
                LightBarButton.Text("ADD", onClick = { navigateTo({ AddScreen(it, shown) }) }),
                LightBarButton.LightIcon(LightIcons.LARGE_LIST, onClick = { navigateTo({ WeekScreen(it, shown) }) }, contentDescription = "Week"),
            ),
            onSwipeLeft = next,
            onSwipeRight = prev,
        ) {
            PlateScroll {
                Hero(n(total.kcal))
                Line(kcalStatus(total.kcal, settings.goals.kcal))
                macroLines(total, settings, includeMicros = false).forEach { Line(it) }
                // fiber, added sugar and sodium only show up when one needs attention
                if (settings.trackMicros && log.entries.isNotEmpty()) {
                    val dayDone = !isToday || java.time.LocalTime.now().hour >= FIBER_CHECK_HOUR
                    microWarnings(total, partial = log.microsKnown < log.entries.size, dayDone = dayDone).forEach { Line(it) }
                }
                Gap(1.5f)
                if (settings.supplements.isNotEmpty()) {
                    val done = settings.supplements.count { it.id in log.taken }
                    ListRow(
                        title = "Supplements",
                        trailing = "$done of ${settings.supplements.size}",
                        onClick = { navigateTo({ SupplementsScreen(it, shown) }) },
                    )
                }
                if (log.entries.isEmpty()) {
                    Line(if (isToday) "Nothing logged yet." else "Nothing logged.", lighten = true)
                } else {
                    log.entries.forEach { e ->
                        ListRow(
                            title = e.name,
                            trailing = n(e.total.kcal),
                            detail = clock(e.time) + "  ·  " + macroDetail(e.total, settings, includeKcal = false),
                            onClick = { navigateTo({ EntryScreen(it, shown, e.id) }) },
                        )
                    }
                }
            }
        }
    }
}

/** Today's fiber is only judged from this hour on; earlier, every day starts out "under". */
private const val FIBER_CHECK_HOUR = 18

@InitialScreen
class HomeScreen(sealedActivity: SealedLightActivity) : DayScreenBase(sealedActivity, null)

class DayScreen(sealedActivity: SealedLightActivity, date: LocalDate) : DayScreenBase(sealedActivity, date)
