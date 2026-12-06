package com.keegantaylor.plate.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.keegantaylor.plate.ui.PlateFrame
import com.keegantaylor.plate.ui.back
import com.keegantaylor.plate.ui.n
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.SimpleLightScreen
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightIcon
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.textentry.LightTextEditResult
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.thelightphone.sdk.ui.lightClickable

data class NumberField(
    val key: String,
    val label: String,
    val unit: String,
    val value: Int?,
    val maxDigits: Int = 3,
    /** Can be left blank, meaning "not known" (fiber, added sugar, sodium). A typed 0 stays 0. */
    val optional: Boolean = false,
)

data class NumberEntryResult(
    /** Every mandatory field, and the optional ones that were filled in. */
    val values: Map<String, Int>,
    /** Every field that was on the pad, so a cleared optional field reads as "now unknown". */
    val shown: Set<String>,
    val name: String?,
    val saveAsFood: Boolean,
)

/**
 * The number pad. Every number in Plate goes through here: quick add, food values, goals.
 *
 * Fields stack at the top; tap one to make it active, or use → to step through them. The first
 * digit typed into a field replaces what's there, like a calculator, so changing "40" to "45"
 * is two taps, not four.
 *
 * [name]: null hides the name row; otherwise it's shown and can be edited with the keyboard.
 * [allowSaveFood]: shows a star in the bottom bar; with it on, logging also saves a food,
 * which needs a name, so the keyboard opens for one before finishing.
 */
private const val PER_PAGE = 4

class NumberEntryScreen(
    sealedActivity: SealedLightActivity,
    private val title: String,
    private val fields: List<NumberField>,
    private val action: String,
    private val name: String? = null,
    private val allowSaveFood: Boolean = false,
    private val note: String? = null,
) : SimpleLightScreen<NumberEntryResult>(sealedActivity) {

    // State lives on the screen, not in `remember`: the keyboard takes this screen out of
    // composition while it's open, and anything remembered would be lost (a typed name included).
    private val digits = mutableStateListOf(*fields.map {
        if (it.optional) it.value?.toString() ?: "" else it.value?.takeIf { v -> v > 0 }?.toString() ?: ""
    }.toTypedArray())
    private var active by mutableIntStateOf(0)
    private var fresh by mutableStateOf(true)
    private var nameText by mutableStateOf(name)
    private var star by mutableStateOf(false)

    @Composable
    override fun Content() {

        fun activate(i: Int) {
            active = i
            fresh = true
        }

        fun type(d: Char) {
            val cur = if (fresh) "" else digits[active]
            fresh = false
            val next = (cur + d).trimStart('0').ifEmpty { if (fields[active].optional) "0" else "" }
            if (next.length <= fields[active].maxDigits) digits[active] = next
        }

        fun delete() {
            fresh = false
            digits[active] = digits[active].dropLast(1)
        }

        fun values() = fields.mapIndexedNotNull { i, f ->
            val v = digits[i].toIntOrNull()
            when {
                v != null -> f.key to v
                f.optional -> null
                else -> f.key to 0
            }
        }.toMap()

        fun askName(then: (String) -> Unit) {
            editText(title = "Name", text = nameText.orEmpty(), singleLine = true, submitLabel = "DONE") { r ->
                if (r is LightTextEditResult.Submitted && r.text.isNotBlank()) {
                    nameText = r.text.trim()
                    then(r.text.trim())
                }
            }
        }

        fun finish() {
            val v = values()
            if (v.values.all { it == 0 } && fields.size > 1) return // nothing entered
            val keys = fields.map { it.key }.toSet()
            val needsName = (name != null || star) && nameText.isNullOrBlank()
            if (needsName) askName { goBack(NumberEntryResult(v, keys, it, star)) }
            else goBack(NumberEntryResult(v, keys, nameText, star))
        }

        val bottom = if (allowSaveFood) listOf(
            LightBarButton.LightIcon(
                if (star) LightIcons.STAR else LightIcons.STAR_OUTLINE,
                onClick = { star = !star },
                contentDescription = if (star) "Will save as a food" else "Save as a food",
            ),
            LightBarButton.Text(action, onClick = ::finish),
            null,
        ) else listOf(LightBarButton.Text(action, onClick = ::finish))

        PlateFrame(title = title, left = back { goBack(null) }, bottom = bottom) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 1f.gridUnitsAsDp())) {
                if (nameText != null || name != null) {
                    FieldRow(
                        label = "Name",
                        value = nameText?.ifBlank { null } ?: "Tap to name",
                        active = false,
                        lightenValue = nameText.isNullOrBlank(),
                        isText = true,
                        onClick = { askName { } },
                    )
                }
                // four fields to a page, so the keypad keeps its size; → walks across pages
                val page = active / PER_PAGE
                val pages = (fields.size + PER_PAGE - 1) / PER_PAGE
                fields.forEachIndexed { i, f ->
                    if (i / PER_PAGE != page) return@forEachIndexed
                    val shown = digits[i].toIntOrNull()?.let { n(it) } ?: if (f.optional) "—" else "0"
                    FieldRow(
                        label = f.label,
                        value = "$shown ${f.unit}",
                        active = i == active,
                        lightenValue = digits[i].isEmpty() && i != active,
                        onClick = { activate(i) },
                    )
                }
                // a short last page keeps empty rows, so the keypad stays the same size on every page
                if (pages > 1) {
                    val onPage = fields.indices.count { it / PER_PAGE == page }
                    repeat(PER_PAGE - onPage) {
                        Box(Modifier.alpha(0f)) {
                            FieldRow(label = " ", value = " ", active = false, lightenValue = false, onClick = {})
                        }
                    }
                }
                if (pages > 1) {
                    LightText(
                        "${page + 1} of $pages  ›",
                        variant = LightTextVariant.Detail,
                        lighten = true,
                        modifier = Modifier.lightClickable { activate(((page + 1) % pages) * PER_PAGE) },
                    )
                }
                if (star) {
                    LightText("Also saved as a food", variant = LightTextVariant.Detail, lighten = true)
                }
                if (note != null) {
                    LightText(note, variant = LightTextVariant.Detail, lighten = true)
                }
            }
            Keypad(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 2f.gridUnitsAsDp(), vertical = 0.5f.gridUnitsAsDp()),
                onDigit = ::type,
                onDelete = ::delete,
                onNext = { activate((active + 1) % fields.size) },
                showNext = fields.size > 1,
            )
        }
    }
}

@Composable
private fun FieldRow(label: String, value: String, active: Boolean, lightenValue: Boolean, isText: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .lightClickable(onClick = onClick)
            .padding(vertical = 0.2f.gridUnitsAsDp()),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LightText(label, variant = LightTextVariant.Copy, lighten = !active)
        // names run long, so they sit at body size; numbers stay big
        LightText(
            value,
            variant = if (isText) LightTextVariant.Copy else LightTextVariant.Heading,
            underline = active,
            lighten = lightenValue,
            monospace = !isText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            align = TextAlign.End,
            modifier = Modifier.weight(1f, fill = false).padding(start = 1f.gridUnitsAsDp()),
        )
    }
}

@Composable
private fun Keypad(modifier: Modifier, onDigit: (Char) -> Unit, onDelete: () -> Unit, onNext: () -> Unit, showNext: Boolean) {
    val rows = listOf("123", "456", "789")
    Column(modifier, verticalArrangement = Arrangement.SpaceEvenly) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth().weight(1f)) {
                row.forEach { c -> Key(Modifier.weight(1f), onClick = { onDigit(c) }) { Digit(c) } }
            }
        }
        Row(Modifier.fillMaxWidth().weight(1f)) {
            Key(Modifier.weight(1f), onClick = onDelete) { LightIcon(LightIcons.DELETE, size = 2f, contentDescription = "Delete") }
            Key(Modifier.weight(1f), onClick = { onDigit('0') }) { Digit('0') }
            if (showNext) {
                Key(Modifier.weight(1f), onClick = onNext) { LightIcon(LightIcons.ARROW_RIGHT, size = 2f, contentDescription = "Next field") }
            } else {
                Box(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Key(modifier: Modifier, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(modifier.fillMaxHeight().lightClickable(onClick = onClick), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun Digit(c: Char) = LightText(c.toString(), variant = LightTextVariant.Subtitle, align = TextAlign.Center)
