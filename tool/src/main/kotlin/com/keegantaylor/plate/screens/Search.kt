package com.keegantaylor.plate.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.keegantaylor.plate.ui.Gap
import com.keegantaylor.plate.ui.Line
import com.thelightphone.sdk.SimpleLightScreen
import com.thelightphone.sdk.textentry.LightTextEditResult
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant

/**
 * Search for a food list, held by the screen so it survives the keyboard.
 * The top-right button is a magnifier; once a search is on it becomes ✕ to clear it.
 */
class FoodSearch {
    var query by mutableStateOf("")
        private set

    val active get() = query.isNotBlank()

    fun button(screen: SimpleLightScreen<*>) = if (active) {
        LightBarButton.LightIcon(LightIcons.CLOSE, onClick = { query = "" }, contentDescription = "Clear search")
    } else {
        LightBarButton.LightIcon(LightIcons.SEARCH, onClick = { open(screen) }, contentDescription = "Search foods")
    }

    fun open(screen: SimpleLightScreen<*>) {
        screen.editText(title = "Search foods", text = query, singleLine = true, submitLabel = "SEARCH") { r ->
            if (r is LightTextEditResult.Submitted) query = r.text.trim()
        }
    }

    /** "Matching “chick”  ·  3 foods", or a no-match line, above the results. */
    @Composable
    fun Header(count: Int) {
        if (!active) return
        if (count == 0) {
            Line("No saved foods match “$query”.", lighten = true)
        } else {
            LightText(
                "Matching “$query”  ·  ${if (count == 1) "1 food" else "$count foods"}",
                variant = LightTextVariant.Detail,
                lighten = true,
            )
            Gap(0.5f)
        }
    }
}
