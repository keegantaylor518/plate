package com.keegantaylor.plate

import com.keegantaylor.plate.data.FoodNames.clean
import com.keegantaylor.plate.data.OpenFoodFacts
import com.keegantaylor.plate.data.OpenFoodFacts.Lookup
import kotlin.test.Test
import kotlin.test.assertEquals

class FoodNamesTest {
    @Test
    fun allCapsBecomesTitleCase() {
        assertEquals("Chocolate Chip Energy Bar", clean("CHOCOLATE CHIP ENERGY BAR"))
        assertEquals("Oats 'n Honey Granola Bars", clean("OATS 'N HONEY GRANOLA BARS"))
        assertEquals("Mac and Cheese with Bacon", clean("MAC AND CHEESE WITH BACON"))
        assertEquals("Peanut Butter", clean("peanut butter"))
    }

    @Test
    fun mixedCaseAndShortAcronymsAreLeftAlone() {
        assertEquals("Chocolate Sea Salt RXBAR", clean("Chocolate Sea Salt RXBAR"))
        assertEquals("Grass Fed Ground Beef 80/20", clean("Grass Fed Ground Beef 80/20"))
        assertEquals("Total 0% Milkfat", clean("Total 0% Milkfat"))
        assertEquals("BBQ", clean("BBQ"))
    }

    @Test
    fun packageSizesAreDropped() {
        assertEquals("Barilla Linguine", clean("Barilla Linguine n.13"))
        assertEquals("Greek Yogurt", clean("Greek Yogurt 32 oz"))
        assertEquals("Sparkling Water", clean("Sparkling Water 12 x 355 ml"))
        assertEquals("Granola Bars", clean("Granola Bars (6 ct)"))
        assertEquals("Linguine collezione", clean("Linguine collezione 500g"))
        assertEquals("30g Protein Shake", clean("30g Protein Shake"))
        assertEquals("Whole Milk", clean("Whole Milk 1.5 L"))
    }

    @Test
    fun parserPrefersTheEnglishName() {
        val barilla = """{"status":1,"product":{"brands":"Barilla","lang":"fr","product_name":"Pâtes linguine collezione 500g","product_name_en":"Barilla Linguine n.13","nutriments":{"energy-kcal_serving":287,"proteins_serving":10}}}"""
        assertEquals("Barilla Linguine", (OpenFoodFacts.parse(barilla) as Lookup.Found).name)
        val frOnly = """{"status":1,"product":{"brands":"Barilla","lang":"fr","product_name":"Pâtes linguine","generic_name_en":"pasta","nutriments":{"energy-kcal_serving":287,"proteins_serving":10}}}"""
        assertEquals("Barilla pasta", (OpenFoodFacts.parse(frOnly) as Lookup.Found).name)
        val clif = """{"status":1,"product":{"lang":"en","product_name":"CHOCOLATE CHIP ENERGY BAR","nutriments":{"energy-kcal_serving":250,"proteins_serving":10}}}"""
        assertEquals("Chocolate Chip Energy Bar", (OpenFoodFacts.parse(clif) as Lookup.Found).name)
    }
}
