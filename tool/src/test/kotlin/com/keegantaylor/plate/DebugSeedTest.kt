package com.keegantaylor.plate

import com.keegantaylor.plate.data.PlateFiles
import com.keegantaylor.plate.data.PlateStore
import com.keegantaylor.plate.data.Target
import com.keegantaylor.plate.debug.DebugSeed
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DebugSeedTest {
    @Test
    fun seedsThreeWeeksThatLookLikeABulk() {
        val root = Files.createTempDirectory("plate").toFile()
        val files = object : PlateFiles {
            override fun read(path: String) = File(root, path).takeIf { it.isFile }?.readText()
            override fun write(path: String, text: String) { File(root, path).apply { parentFile?.mkdirs() }.writeText(text) }
            override fun list(dir: String) = File(root, dir).listFiles()?.map { it.name }.orEmpty()
        }
        val today = LocalDate.of(2026, 12, 5)
        val store = PlateStore(files, today = { today }, now = { LocalTime.NOON })
        DebugSeed.seedIfEmpty(store)
        assertEquals(23, store.foods().size)
        val days = (21 downTo 1).map { store.day(today.minusDays(it.toLong())) }.filter { it.entries.isNotEmpty() }
        assertEquals(19, days.size)
        val hits = days.count { Target.onTarget(it.total, store.settings().goals) == true }
        days.forEach { println("${it.date}  ${it.total.kcal} kcal  ${it.total.protein} g  ${Target.onTarget(it.total, store.settings().goals)}") }
        println("today ${store.day(today).total}  hits $hits/${days.size}")
        assertTrue(days.all { it.total.kcal in 1500..4500 })
        // seeding twice must not duplicate
        DebugSeed.seedIfEmpty(store)
        assertEquals(23, store.foods().size)
    }
}
