package com.keegantaylor.plate.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.keegantaylor.plate.data.Goals
import com.keegantaylor.plate.data.Macros
import com.keegantaylor.plate.data.Settings
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightBottomBar
import com.thelightphone.sdk.ui.LightBottomBarItem
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightScrollView
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.LightTheme
import com.thelightphone.sdk.ui.LightThemeController
import com.thelightphone.sdk.ui.LightThemeTokens
import com.thelightphone.sdk.ui.LightTopBar
import com.thelightphone.sdk.ui.LightTopBarButton
import com.thelightphone.sdk.ui.LightTopBarCenter
import com.thelightphone.sdk.ui.designVerticalPxToSp
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.thelightphone.sdk.ui.lightClickable
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The frame every Plate screen uses: Light theme, top bar, content, optional bottom bar. */
@Composable
fun PlateFrame(
    title: String,
    left: LightTopBarButton? = null,
    right: LightTopBarButton? = null,
    bottom: List<LightBottomBarItem?>? = null,
    onSwipeLeft: (() -> Unit)? = null,
    onSwipeRight: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val themeColors by LightThemeController.colors.collectAsState()
    LightTheme(colors = themeColors) {
        Column(
            Modifier
                .fillMaxSize()
                .background(LightThemeTokens.colors.background)
        ) {
            LightTopBar(
                leftButton = left,
                center = LightTopBarCenter.Text(title),
                rightButton = right,
                modifier = Modifier.padding(bottom = 0.25f.gridUnitsAsDp()),
            )
            val threshold = with(LocalDensity.current) { 3f.gridUnitsAsDp().toPx() }
            var swipe = Modifier.weight(1f).fillMaxWidth()
            if (onSwipeLeft != null || onSwipeRight != null) {
                swipe = swipe.pointerInput(onSwipeLeft, onSwipeRight) {
                    var total = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { total = 0f },
                        onDragEnd = {
                            if (total <= -threshold) onSwipeLeft?.invoke()
                            if (total >= threshold) onSwipeRight?.invoke()
                        },
                        onHorizontalDrag = { change, amount -> total += amount; change.consume() },
                    )
                }
            }
            Column(swipe) { content() }
            if (bottom != null) LightBottomBar(items = bottom)
        }
    }
}

/** Scrolling body with Light's scroll bar and the standard one-unit gutter. */
@Composable
fun ColumnScope.PlateScroll(content: @Composable ColumnScope.() -> Unit) {
    LightScrollView(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(start = 1f.gridUnitsAsDp()),
        content = content,
    )
}

fun back(onClick: () -> Unit) = LightBarButton.LightIcon(LightIcons.BACK, onClick = onClick, contentDescription = "Back")

/** The one big number on a page. Same scale as the Weather tool's temperature. */
@Composable
fun Hero(text: String, unit: String? = null) {
    val base = LightThemeTokens.typography.title
    val style = base.copy(
        fontSize = (base.fontSize.value * 0.8f).designVerticalPxToSp(),
        lineHeight = (base.fontSize.value * 0.8f * 1.05f).designVerticalPxToSp(),
    )
    Row(verticalAlignment = Alignment.Bottom) {
        Text(text = text, style = style, color = LightThemeTokens.colors.content)
        if (unit != null) {
            LightText(
                unit.uppercase(),
                variant = LightTextVariant.Button,
                modifier = Modifier.padding(start = 0.5f.gridUnitsAsDp(), bottom = 0.6f.gridUnitsAsDp()),
            )
        }
    }
}

@Composable
private fun compactCopy(): TextStyle {
    val base = LightThemeTokens.typography.copy
    return base.copy(
        fontSize = base.fontSize.value.designVerticalPxToSp(),
        lineHeight = (base.fontSize.value * 1.2f).designVerticalPxToSp(),
    )
}

/** A line of body copy under the hero. */
@Composable
fun Line(text: String, lighten: Boolean = false) {
    val colors = LightThemeTokens.colors
    Text(text, style = compactCopy(), color = if (lighten) colors.contentSecondary else colors.content)
}

/** A tappable row: name on top, small detail under it. Light's list pattern. */
@Composable
fun ListRow(title: String, detail: String? = null, trailing: String? = null, lighten: Boolean = false, onClick: (() -> Unit)? = null) {
    val mod = Modifier
        .fillMaxWidth()
        .let { if (onClick != null) it.lightClickable(onClick = onClick) else it }
        .padding(end = 1f.gridUnitsAsDp(), bottom = 1f.gridUnitsAsDp())
    Column(mod) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            LightText(
                title,
                variant = LightTextVariant.Copy,
                lighten = lighten,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (trailing != null) {
                LightText(trailing, variant = LightTextVariant.Copy, lighten = lighten, align = TextAlign.End, monospace = true,
                    modifier = Modifier.padding(start = 1f.gridUnitsAsDp()))
            }
        }
        if (detail != null) LightText(detail, variant = LightTextVariant.Detail, lighten = true)
    }
}

/** Small caps section label, used sparingly. */
@Composable
fun Section(text: String) {
    LightText(
        text.uppercase(),
        variant = LightTextVariant.Detail,
        lighten = true,
        modifier = Modifier.padding(top = 0.5f.gridUnitsAsDp(), bottom = 0.5f.gridUnitsAsDp()),
    )
}

@Composable
fun Gap(units: Float = 1f) = Box(Modifier.padding(top = units.gridUnitsAsDp()))

// ---- formatting --------------------------------------------------------------------------------

fun n(v: Int): String = String.format(Locale.US, "%,d", v)

/** "1,160 left" / "160 over" / "1,840 eaten", against an optional goal. */
fun kcalStatus(eaten: Int, goal: Int?): String = when {
    goal == null -> "kcal eaten"
    eaten <= goal -> "kcal  ·  ${n(goal - eaten)} left of ${n(goal)}"
    else -> "kcal  ·  ${n(eaten - goal)} over ${n(goal)}"
}

fun gramsLine(label: String, value: Int, goal: Int?): String =
    if (goal == null) "$value g $label" else "$value of $goal g $label"

/** The lines under the hero: protein always, carbs and fat when tracked. */
fun macroLines(total: Macros, settings: Settings, includeMicros: Boolean = true): List<String> {
    val g: Goals = settings.goals
    val lines = mutableListOf(gramsLine("protein", total.protein, g.protein))
    if (settings.trackCarbsFat) {
        lines += gramsLine("carbs", total.carbs, g.carbs)
        lines += gramsLine("fat", total.fat, g.fat)
    }
    // a total with nothing known says nothing useful, so it's left off
    if (includeMicros && settings.trackMicros && (total.fiber != null || total.addedSugar != null || total.sodium != null)) {
        lines += microsLine(total)
    }
    return lines
}

/** "18 g fiber  ·  12 g added sugar  ·  2,100 mg sodium", leaving out what isn't known. */
fun microsLine(m: Macros): String {
    val parts = listOfNotNull(
        m.fiber?.let { "$it g fiber" },
        m.addedSugar?.let { "$it g added sugar" },
        m.sodium?.let { "${n(it)} mg sodium" },
    )
    return if (parts.isEmpty()) "Fiber, added sugar, sodium not listed" else parts.joinToString("  ·  ")
}

/** One-line summary for a list row: "520 kcal · 42 g protein". */
fun macroDetail(m: Macros, settings: Settings, includeKcal: Boolean = true): String {
    val parts = mutableListOf<String>()
    if (includeKcal) parts += "${n(m.kcal)} kcal"
    parts += "${m.protein} g protein"
    if (settings.trackCarbsFat) {
        parts += "${m.carbs} g carbs"
        parts += "${m.fat} g fat"
    }
    return parts.joinToString("  ·  ")
}

private val DAY_FMT = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)
private val DOW_FMT = DateTimeFormatter.ofPattern("EEE d", Locale.US)
private val CLOCK_FMT = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
private val MONTH_DAY = DateTimeFormatter.ofPattern("MMM d", Locale.US)

fun dayTitle(date: LocalDate, today: LocalDate): String = when (date) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> date.format(DAY_FMT)
}

fun weekdayLabel(date: LocalDate): String = date.format(DOW_FMT)

fun weekTitle(monday: LocalDate, today: LocalDate): String {
    val thisMonday = today.minusDays((today.dayOfWeek.value - 1).toLong())
    return when (monday) {
        thisMonday -> "This week"
        thisMonday.minusWeeks(1) -> "Last week"
        else -> "Week of ${monday.format(MONTH_DAY)}"
    }
}

fun clock(hhmm: String): String = runCatching {
    java.time.LocalTime.parse(hhmm).format(CLOCK_FMT)
}.getOrDefault(hhmm)

/**
 * Daily reference values from US nutrition labels (FDA daily values): sodium and added sugar are
 * limits, fiber is a minimum.
 */
const val SODIUM_LIMIT_MG = 2300
const val ADDED_SUGAR_LIMIT_G = 50
const val FIBER_MIN_G = 28

/** "Close to" a limit starts at 90% of it. */
const val CLOSE = 0.9

/**
 * The day page only mentions fiber, added sugar and sodium when one needs attention:
 * sodium or added sugar close to or over its limit, or fiber under its minimum.
 *
 * Totals only count entries that know the value. For a limit, a partial total can only grow, so
 * it reads "at least". For fiber, a partial total could be too low, so it reads "logged".
 * Fiber is only judged once the day is mostly done ([dayDone]): every morning starts under it.
 */
fun microWarnings(total: Macros, partial: Boolean, dayDone: Boolean): List<String> = buildList {
    fun limit(value: Int?, limit: Int, what: String, unit: String) {
        if (value == null || value < limit * CLOSE) return
        val amount = (if (partial) "At least " else "") + "${n(value)} $unit $what"
        add(amount + if (value > limit) ", over the ${n(limit)} $unit limit" else ", close to the ${n(limit)} $unit limit")
    }
    limit(total.sodium, SODIUM_LIMIT_MG, "sodium", "mg")
    limit(total.addedSugar, ADDED_SUGAR_LIMIT_G, "added sugar", "g")
    val fiber = total.fiber
    if (dayDone && fiber != null && fiber < FIBER_MIN_G) {
        add("${n(fiber)} g fiber${if (partial) " logged" else ""}, under the $FIBER_MIN_G g minimum")
    }
}
