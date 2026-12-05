package com.keegantaylor.plate.screens

import android.Manifest
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.keegantaylor.plate.Plate
import com.keegantaylor.plate.data.OpenFoodFacts
import com.keegantaylor.plate.data.OpenFoodFacts.Lookup
import com.keegantaylor.plate.data.PlateStore
import com.keegantaylor.plate.data.nutriScoreLabel
import com.keegantaylor.plate.ui.Gap
import com.keegantaylor.plate.ui.Line
import com.keegantaylor.plate.ui.PlateFrame
import com.keegantaylor.plate.ui.PlateScroll
import com.keegantaylor.plate.ui.back
import com.thelightphone.sdk.LightQrCodeScanner
import com.thelightphone.sdk.checkPermission
import com.thelightphone.sdk.rememberPermissionRequestLauncher
import com.thelightphone.sdk.shared.LightServiceMethod
import com.thelightphone.sdk.shared.asKotlinResult
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.SimpleLightScreen
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightBarcodeFormats
import com.thelightphone.sdk.ui.LightTheme
import com.thelightphone.sdk.ui.LightThemeController
import com.thelightphone.sdk.ui.LightThemeTokens
import java.time.LocalDate

private val PACKAGE_CODES = listOf(
    LightBarcodeFormats.UPC_A,
    LightBarcodeFormats.UPC_E,
    LightBarcodeFormats.EAN_13,
    LightBarcodeFormats.EAN_8,
)

private enum class Camera { Checking, Granted, Denied }

/**
 * The camera. Returns the barcode's digits.
 *
 * Plate asks for camera permission itself before showing the SDK scanner, because the
 * scanner's own denial message talks about QR codes.
 */
class ScanScreen(sealedActivity: SealedLightActivity) : SimpleLightScreen<String>(sealedActivity) {

    // willShow also fires when the app resumes, e.g. coming back from the permission prompt
    private var resumes by mutableIntStateOf(0)
    private var camera by mutableStateOf(Camera.Checking)
    private var asked = false

    override fun willShow() {
        resumes++
    }

    @Composable
    override fun Content() {
        var scanned by remember { mutableStateOf<String?>(null) }
        val launcher = rememberPermissionRequestLauncher(Manifest.permission.CAMERA)

        LaunchedEffect(resumes) {
            run {
                val granted = checkPermission(Manifest.permission.CAMERA).asKotlinResult
                    .map { it.permissionResult == LightServiceMethod.GetPermission.Result.Granted }
                    .getOrDefault(false)
                camera = when {
                    granted -> Camera.Granted
                    !asked -> {
                        asked = true
                        launcher?.launch()
                        Camera.Checking
                    }
                    else -> Camera.Denied
                }
            }
        }
        // the scanner asks for navigation to wait until it has handed over the result
        LaunchedEffect(scanned) {
            scanned?.let { goBack(it) }
        }

        if (camera == Camera.Granted) {
            val themeColors by LightThemeController.colors.collectAsState()
            LightTheme(colors = themeColors) {
                LightQrCodeScanner(
                    title = "Scan barcode",
                    formats = PACKAGE_CODES,
                    onScanned = {},
                    onScannedBarcode = { if (scanned == null) scanned = it.value },
                    onBack = { goBack(null) },
                    modifier = Modifier.background(LightThemeTokens.colors.background),
                )
            }
        } else {
            PlateFrame(
                title = "Scan barcode",
                left = back { goBack(null) },
                bottom = if (camera == Camera.Denied) listOf(LightBarButton.Text("ALLOW CAMERA", onClick = { launcher?.launch() })) else null,
            ) {
                PlateScroll {
                    Gap(4f)
                    if (camera == Camera.Denied) {
                        Line("Plate needs the camera to read barcodes.")
                        Gap(0.5f)
                        Line("The camera is only used while this screen is open. Nothing is recorded or saved.", lighten = true)
                    }
                }
            }
        }
    }
}

/**
 * Looks a scanned code up, then opens the number pad filled with what it found so the label
 * can be checked before anything is saved. Not found, or no connection: an empty pad, and the
 * food is still saved with its barcode, so it never needs looking up again.
 */
class LookupScreen(
    sealedActivity: SealedLightActivity,
    private val date: LocalDate,
    private val barcode: String,
) : SimpleLightScreen<Unit>(sealedActivity) {

    private val store: PlateStore by lazy { Plate.store(lightContext.fileShare) }
    private var result by mutableStateOf<Lookup?>(null)
    private var attempt by mutableIntStateOf(0)
    private var lookedUp = -1

    private fun openPad(name: String, values: com.keegantaylor.plate.data.Macros?, note: String, nutriScore: String? = null) {
        val settings = store.settings()
        navigateTo({
            // the label has all four, and scanned data can be wrong in any of them, so all four are checkable
            NumberEntryScreen(it, "Check label", macroFields(values, settings, all = true), action = "LOG", name = name, note = note)
        }) { r ->
            val food = store.saveFood(null, r.name ?: name, r.toMacros(values), barcode = barcode, nutriScore = nutriScore)
            store.addEntry(date, food.name, food.perServing, foodId = food.id)
            goBack(Unit)
        }
    }

    private fun openFound(r: Lookup.Found) {
        val basis = if (r.per100g) "Per 100 g (no serving size listed)" else "Per ${r.basis}"
        val score = nutriScoreLabel(r.nutriScore)?.let { "  ·  Nutri-Score $it" }.orEmpty()
        openPad(r.name, r.perServing, "$basis$score  ·  Open Food Facts", r.nutriScore)
    }

    @Composable
    override fun Content() {
        LaunchedEffect(attempt) {
            // opening the pad takes this screen out of composition; don't look up again on return
            if (lookedUp == attempt) return@LaunchedEffect
            lookedUp = attempt
            result = null
            val r = OpenFoodFacts.lookup(barcode)
            result = r
            if (r is Lookup.Found) openFound(r)
        }

        val r = result
        PlateFrame(
            title = "Barcode",
            left = back { goBack(null) },
            bottom = when (r) {
                Lookup.Offline -> listOf(
                    LightBarButton.Text("RETRY", onClick = { attempt++ }),
                    LightBarButton.Text("TYPE IT", onClick = { openPad("", null, "Barcode $barcode") }),
                )
                Lookup.NotFound, Lookup.NoNutrition -> listOf(
                    LightBarButton.Text("TYPE IT IN", onClick = { openPad("", null, "Barcode $barcode") }),
                )
                is Lookup.Found -> listOf(LightBarButton.Text("CHECK LABEL", onClick = { openFound(r) }))
                null -> null
            },
        ) {
            PlateScroll {
                Gap(4f)
                when (r) {
                    null -> Line("Looking up $barcode…", lighten = true)
                    is Lookup.Found -> Line("Found it.", lighten = true)
                    Lookup.NotFound -> {
                        Line("Not in Open Food Facts.")
                        Gap(0.5f)
                        Line("Type the label in once. Plate keeps it with this barcode, so the next scan is instant.", lighten = true)
                    }
                    Lookup.NoNutrition -> {
                        Line("Found the product, but no nutrition facts.")
                        Gap(0.5f)
                        Line("Type the label in once. Plate keeps it with this barcode, so the next scan is instant.", lighten = true)
                    }
                    Lookup.Offline -> {
                        Line("Couldn't reach Open Food Facts.")
                        Gap(0.5f)
                        Line("Check your connection and retry, or type the label in.", lighten = true)
                    }
                }
            }
        }
    }
}
