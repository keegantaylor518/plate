package com.keegantaylor.plate.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

/**
 * Barcode lookups against Open Food Facts (openfoodfacts.org): a free, open product database
 * with no account or key. Only the barcode number is sent. Plate asks once per product: after
 * that the food is saved with its barcode and later scans never touch the network.
 */
object OpenFoodFacts {

    sealed interface Lookup {
        /** [basis] says what one serving is, e.g. "1 portion (28 g)" or "100 g". */
        data class Found(
            val name: String,
            val perServing: Macros,
            val basis: String,
            val per100g: Boolean,
            val nutriScore: String? = null,
        ) : Lookup
        data object NotFound : Lookup
        data object NoNutrition : Lookup
        data object Offline : Lookup
    }

    private const val FIELDS = "product_name,product_name_en,generic_name_en,lang,brands,serving_size,serving_quantity,nutriscore_grade,nutriments"
    private const val USER_AGENT = "Plate/1.1.0 (Light Phone tool; github.com/keegantaylor518/plate)"
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun lookup(barcode: String): Lookup = withContext(Dispatchers.IO) {
        val digits = barcode.filter(Char::isDigit)
        if (digits.isEmpty()) return@withContext Lookup.NotFound
        try {
            val conn = URL("https://world.openfoodfacts.org/api/v2/product/$digits?fields=$FIELDS").openConnection() as HttpURLConnection
            conn.connectTimeout = 8_000
            conn.readTimeout = 8_000
            conn.setRequestProperty("User-Agent", USER_AGENT)
            conn.setRequestProperty("Accept", "application/json")
            try {
                when (conn.responseCode) {
                    200 -> parse(conn.inputStream.bufferedReader().use { it.readText() })
                    404 -> Lookup.NotFound
                    else -> Lookup.Offline
                }
            } finally {
                conn.disconnect()
            }
        } catch (e: java.io.IOException) {
            Lookup.Offline
        }
    }

    /** Pure parsing, kept separate so it can be tested without a network. */
    fun parse(body: String): Lookup {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return Lookup.NotFound
        if (root["status"]?.jsonPrimitive?.intOrNull != 1) return Lookup.NotFound
        val product = root["product"] as? JsonObject ?: return Lookup.NotFound
        val n = product["nutriments"] as? JsonObject ?: return Lookup.NoNutrition

        fun num(key: String): Double? = n[key]?.jsonPrimitive?.doubleOrNull
        fun kcal(suffix: String): Double? = num("energy-kcal$suffix") ?: num("energy-kj$suffix")?.let { it / 4.184 }

        val grade = nutriScoreLabel(product.str("nutriscore_grade"))?.lowercase()
        // the English name when there is one; a foreign-language name only as a last resort
        val brand = product.str("brands")?.substringBefore(',')?.trim()
        val english = product.str("product_name_en")
            ?: product.str("product_name")?.takeIf { (product.str("lang") ?: "en") == "en" }
            ?: product.str("generic_name_en")?.let { g -> listOfNotNull(brand, g).joinToString(" ") }
        val name = FoodNames.clean(english ?: product.str("product_name") ?: brand ?: "Scanned food")

        val servingKcal = kcal("_serving")
        if (servingKcal != null) {
            val m = Macros(
                kcal = servingKcal.roundToInt(),
                protein = (num("proteins_serving") ?: 0.0).roundToInt(),
                carbs = (num("carbohydrates_serving") ?: 0.0).roundToInt(),
                fat = (num("fat_serving") ?: 0.0).roundToInt(),
                fiber = num("fiber_serving")?.roundToInt(),
                addedSugar = num("added-sugars_serving")?.roundToInt(),
                sodium = num("sodium_serving")?.let { (it * 1000).roundToInt() }, // grams in Open Food Facts
            )
            val basis = product.str("serving_size") ?: "1 serving"
            return Lookup.Found(name, m, basis, per100g = false, nutriScore = grade)
        }

        val kcal100 = kcal("_100g") ?: return Lookup.NoNutrition
        val m = Macros(
            kcal = kcal100.roundToInt(),
            protein = (num("proteins_100g") ?: 0.0).roundToInt(),
            carbs = (num("carbohydrates_100g") ?: 0.0).roundToInt(),
            fat = (num("fat_100g") ?: 0.0).roundToInt(),
            fiber = num("fiber_100g")?.roundToInt(),
            addedSugar = num("added-sugars_100g")?.roundToInt(),
            sodium = num("sodium_100g")?.let { (it * 1000).roundToInt() },
        )
        return Lookup.Found("$name (100 g)", m, "100 g", per100g = true, nutriScore = grade)
    }

    private fun JsonObject.str(key: String): String? =
        this[key]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

    /** UPC-A, EAN-13 and Open Food Facts' own codes differ only by leading zeros. */
    fun sameCode(a: String, b: String): Boolean = a.trimStart('0') == b.trimStart('0')
}
