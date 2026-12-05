package com.keegantaylor.plate.debug

import androidx.compose.runtime.Composable
import com.keegantaylor.plate.Plate
import com.keegantaylor.plate.data.PlateStore
import com.keegantaylor.plate.screens.ConfirmScreen
import com.keegantaylor.plate.screens.LookupScreen
import com.keegantaylor.plate.ui.Gap
import com.keegantaylor.plate.ui.ListRow
import com.keegantaylor.plate.ui.PlateFrame
import com.keegantaylor.plate.ui.PlateScroll
import com.keegantaylor.plate.ui.Section
import com.keegantaylor.plate.ui.back
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.SimpleLightScreen
import com.thelightphone.sdk.textentry.LightTextEditResult

/** DEBUG BUILD ONLY. Barcode lookups without a camera, and reseeding. */
class DebugScreen(sealedActivity: SealedLightActivity) : SimpleLightScreen<Unit>(sealedActivity) {

    private val store: PlateStore by lazy { Plate.store(lightContext.fileShare) }

    private fun lookup(code: String) = navigateTo({ LookupScreen(it, store.today(), code) })

    @Composable
    override fun Content() {
        PlateFrame(title = "Debug", left = back { goBack(null) }) {
            PlateScroll {
                ListRow("Type a barcode", "Runs the real Open Food Facts lookup") {
                    editText(title = "Barcode", text = "", singleLine = true, submitLabel = "LOOK UP") { r ->
                        if (r is LightTextEditResult.Submitted) r.text.filter(Char::isDigit).takeIf { it.isNotEmpty() }?.let(::lookup)
                    }
                }
                ListRow("Reseed test data", "Resets goals, foods and the last three weeks") {
                    navigateTo({ ConfirmScreen(it, "Reseed", "Replace goals, saved foods and the last three weeks with test data?") }) { ok ->
                        if (ok) DebugSeed.seed(store)
                    }
                }
                Gap(1f)
                Section("Test barcodes")
                DebugSeed.testBarcodes.forEach { (code, what) ->
                    ListRow(code, what) { lookup(code) }
                }
            }
        }
    }
}
