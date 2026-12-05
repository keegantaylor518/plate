package com.keegantaylor.plate

import com.keegantaylor.plate.data.Macros
import com.keegantaylor.plate.data.OpenFoodFacts
import com.keegantaylor.plate.data.OpenFoodFacts.Lookup
import com.keegantaylor.plate.data.PlateFiles
import com.keegantaylor.plate.data.PlateStore
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OpenFoodFactsTest {

    // trimmed from a real response (Pringles Original, 0038000138416)
    private val pringles = """
        {"code":"0038000138416","product":{"brands":"Pringles","nutriments":{
          "carbohydrates_100g":57,"carbohydrates_serving":16.2,
          "energy-kcal_100g":536,"energy-kcal_serving":152,
          "fat_100g":32,"fat_serving":9.07,
          "proteins_100g":3.5,"proteins_serving":0.992},
          "product_name":"Original Potato Crisps","nutriscore_grade":"e","serving_quantity":28.349,"serving_size":"1 portion (28.349 g)"},
         "status":1,"status_verbose":"product found"}
    """.trimIndent()

    @Test
    fun usesPerServingValuesWhenListed() {
        val r = OpenFoodFacts.parse(pringles) as Lookup.Found
        assertEquals("Original Potato Crisps", r.name)
        assertEquals(Macros(152, 1, 16, 9), r.perServing)
        assertEquals("1 portion (28.349 g)", r.basis)
        assertEquals(false, r.per100g)
        assertEquals("e", r.nutriScore)
    }

    @Test
    fun fallsBackToPer100gAndSaysSo() {
        val body = """{"status":1,"product":{"product_name":"Oats","nutriments":{"energy-kcal_100g":379,"proteins_100g":13.2}}}"""
        val r = OpenFoodFacts.parse(body) as Lookup.Found
        assertEquals("Oats (100 g)", r.name)
        assertEquals(Macros(379, 13, 0, 0), r.perServing)
        assertTrue(r.per100g)
    }

    @Test
    fun convertsKilojoulesWhenKcalIsMissing() {
        val body = """{"status":1,"product":{"product_name":"Bar","nutriments":{"energy-kj_serving":836.8,"proteins_serving":20}}}"""
        val r = OpenFoodFacts.parse(body) as Lookup.Found
        assertEquals(200, r.perServing.kcal)
    }

    @Test
    fun notFoundAndNoNutrition() {
        assertEquals(Lookup.NotFound, OpenFoodFacts.parse("""{"code":"00000017","status":0,"status_verbose":"no code or invalid code"}"""))
        assertEquals(Lookup.NotFound, OpenFoodFacts.parse("<html>oops</html>"))
        assertEquals(Lookup.NoNutrition, OpenFoodFacts.parse("""{"status":1,"product":{"product_name":"Mystery","nutriments":{}}}"""))
    }

    @Test
    fun brandStandsInForAMissingName() {
        val body = """{"status":1,"product":{"brands":"Fairlife, Coca-Cola","nutriments":{"energy-kcal_serving":150,"proteins_serving":30}}}"""
        assertEquals("Fairlife", (OpenFoodFacts.parse(body) as Lookup.Found).name)
    }

    @Test
    fun aSavedBarcodeMatchesWhateverLeadingZerosTheScannerGives() {
        val root = Files.createTempDirectory("plate").toFile()
        val files = object : PlateFiles {
            override fun read(path: String) = File(root, path).takeIf { it.isFile }?.readText()
            override fun write(path: String, text: String) { File(root, path).apply { parentFile?.mkdirs() }.writeText(text) }
            override fun list(dir: String) = File(root, dir).listFiles()?.map { it.name }.orEmpty()
        }
        val store = PlateStore(files)
        val f = store.saveFood(null, "Crisps", Macros(152, 1), barcode = "0038000138416")
        assertEquals(f.id, store.foodByBarcode("038000138416")?.id) // UPC-A as scanned
        assertNull(store.foodByBarcode("038000138417"))
        // editing the food keeps its barcode
        store.saveFood(f.id, "Pringles", Macros(150, 1))
        assertEquals("Pringles", PlateStore(files).foodByBarcode("38000138416")?.name)
    }
}
