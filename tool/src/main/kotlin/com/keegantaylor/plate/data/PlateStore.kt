package com.keegantaylor.plate.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.UUID

/** The few file operations the store needs. On the phone this is LightFileShare; in tests, a temp folder. */
interface PlateFiles {
    fun read(path: String): String?
    fun write(path: String, text: String)
    fun list(dir: String): List<String>
}

/**
 * Everything Plate keeps, as plain JSON files in the tool's shared folder:
 *
 *   log/2026-12-05.json   one file per day that has entries
 *   data/foods.json       saved foods
 *   data/settings.json    goals and options
 *
 * Both folders are exposed to the Tool Manager and to LightOS backups, so the files are the
 * source of truth and a restore is just files coming back. Files are tiny, so reads are
 * synchronous and cached; [revision] ticks on every change so screens recompose.
 */
class PlateStore(
    private val files: PlateFiles,
    private val clock: () -> Long = System::currentTimeMillis,
    private val today: () -> LocalDate = LocalDate::now,
    private val now: () -> LocalTime = LocalTime::now,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private val days = mutableMapOf<LocalDate, DayLog>()
    private var foodsCache: List<Food>? = null
    private var settingsCache: Settings? = null

    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision

    fun today(): LocalDate = today.invoke()

    // ---- days -------------------------------------------------------------------------------

    fun day(date: LocalDate): DayLog = days.getOrPut(date) {
        readJson(dayPath(date), DayLog.serializer()) ?: DayLog(date.toString())
    }

    fun week(anyDay: LocalDate): WeekSummary {
        val monday = weekStart(anyDay)
        return WeekSummary((0L..6L).map { day(monday.plusDays(it)) })
    }

    fun addEntry(date: LocalDate, name: String, perServing: Macros, servings: Double = 1.0, foodId: String? = null): Entry {
        val entry = Entry(
            id = newId(),
            time = now().format(TIME),
            name = name,
            perServing = perServing,
            servings = servings,
            foodId = foodId,
        )
        val log = day(date)
        saveDay(date, log.copy(entries = (log.entries + entry).sortedBy { it.time }))
        if (foodId != null) markUsed(foodId)
        return entry
    }

    /** Debug seeding: an entry at a given time. */
    fun addEntryAt(date: LocalDate, time: LocalTime, name: String, perServing: Macros, servings: Double, foodId: String?) {
        val entry = Entry(newId(), time.format(TIME), name, perServing, servings, foodId)
        val log = day(date)
        saveDay(date, log.copy(entries = (log.entries + entry).sortedBy { it.time }))
        if (foodId != null) markUsed(foodId)
    }

        fun updateEntry(date: LocalDate, entry: Entry) {
        val log = day(date)
        saveDay(date, log.copy(entries = log.entries.map { if (it.id == entry.id) entry else it }))
    }

    fun deleteEntry(date: LocalDate, entryId: String) {
        val log = day(date)
        saveDay(date, log.copy(entries = log.entries.filterNot { it.id == entryId }))
    }

    fun entry(date: LocalDate, entryId: String): Entry? = day(date).entries.firstOrNull { it.id == entryId }

    private fun saveDay(date: LocalDate, log: DayLog) {
        days[date] = log
        writeJson(dayPath(date), DayLog.serializer(), log)
        bump()
    }

    // ---- foods ------------------------------------------------------------------------------

    /** Most-used first, then most recent: after a week of use, what you eat is at the top. */
    fun foods(): List<Food> = loadFoods().sortedWith(
        compareByDescending<Food> { it.uses }
            .thenByDescending { it.lastUsedMillis }
            .thenBy { it.name.lowercase() }
    )

    fun food(id: String): Food? = loadFoods().firstOrNull { it.id == id }

    fun foodByBarcode(code: String): Food? =
        loadFoods().firstOrNull { it.barcode != null && OpenFoodFacts.sameCode(it.barcode, code) }

    fun saveFood(id: String?, name: String, perServing: Macros, barcode: String? = null, nutriScore: String? = null): Food {
        val existing = id?.let(::food)
        val food = existing?.copy(
            name = name,
            perServing = perServing,
            barcode = barcode ?: existing.barcode,
            nutriScore = nutriScore ?: existing.nutriScore,
        ) ?: Food(id = newId(), name = name, perServing = perServing, barcode = barcode, nutriScore = nutriScore)
        val list = loadFoods().filterNot { it.id == food.id } + food
        storeFoods(list)
        return food
    }

    fun deleteFood(id: String) = storeFoods(loadFoods().filterNot { it.id == id })

    private fun markUsed(id: String) {
        storeFoods(loadFoods().map { if (it.id == id) it.copy(uses = it.uses + 1, lastUsedMillis = clock()) else it })
    }

    private fun loadFoods(): List<Food> = foodsCache
        ?: (readJson(FOODS, ListSerializer(Food.serializer())) ?: emptyList()).also { foodsCache = it }

    private fun storeFoods(list: List<Food>) {
        foodsCache = list
        writeJson(FOODS, ListSerializer(Food.serializer()), list)
        bump()
    }

    // ---- settings ---------------------------------------------------------------------------

    fun settings(): Settings = settingsCache
        ?: (readJson(SETTINGS, Settings.serializer()) ?: Settings()).also { settingsCache = it }

    fun updateSettings(change: (Settings) -> Settings) {
        val next = change(settings())
        settingsCache = next
        writeJson(SETTINGS, Settings.serializer(), next)
        bump()
    }

    // ---- supplements ------------------------------------------------------------------------

    fun toggleTaken(date: LocalDate, supplementId: String) {
        val log = day(date)
        val taken = if (supplementId in log.taken) log.taken - supplementId else log.taken + supplementId
        saveDay(date, log.copy(taken = taken))
    }

    fun saveSupplement(id: String?, name: String, dose: String?): Supplement {
        val s = Supplement(id ?: newId(), name, dose?.takeIf { it.isNotBlank() })
        updateSettings { st ->
            val list = st.supplements
            st.copy(supplements = if (list.any { it.id == s.id }) list.map { if (it.id == s.id) s else it } else list + s)
        }
        return s
    }

    /** Removes it from the checklist. Days it was checked keep the record. */
    fun deleteSupplement(id: String) = updateSettings { st -> st.copy(supplements = st.supplements.filterNot { it.id == id }) }

        // ---- export / reload --------------------------------------------------------------------

    /** Every logged entry as one CSV, oldest first. For spreadsheets. */
    fun exportCsv(): String = buildString {
        appendLine("date,time,name,servings,kcal,protein_g,carbs_g,fat_g,fiber_g,added_sugar_g,sodium_mg")
        val dates = files.list(LOG_DIR)
            .filter { it.endsWith(".json") }
            .mapNotNull { runCatching { LocalDate.parse(it.removeSuffix(".json")) }.getOrNull() }
            .sorted()
        for (date in dates) {
            for (e in day(date).entries) {
                val t = e.total
                appendLine(
                    listOf(
                        date.toString(), e.time, csv(e.name), servingsText(e.servings), t.kcal, t.protein, t.carbs, t.fat,
                        t.fiber ?: "", t.addedSugar ?: "", t.sodium ?: "", // blank = not known
                    ).joinToString(",")
                )
            }
        }
    }

    /** Files may change underneath us (Tool Manager upload, restored backup). Drop caches and re-read. */
    fun reload() {
        days.clear()
        foodsCache = null
        settingsCache = null
        bump()
    }

    // ---- plumbing ---------------------------------------------------------------------------

    private fun bump() {
        _revision.value = _revision.value + 1
    }

    private fun <T> readJson(path: String, serializer: KSerializer<T>): T? {
        val text = files.read(path) ?: return null
        return try {
            json.decodeFromString(serializer, text)
        } catch (e: Exception) {
            // Never overwrite something we couldn't read: set it aside so it can be recovered by hand.
            files.write("$path.unreadable-${clock()}", text)
            null
        }
    }

    private fun <T> writeJson(path: String, serializer: KSerializer<T>, value: T) {
        files.write(path, json.encodeToString(serializer, value))
    }

    private fun newId() = UUID.randomUUID().toString().take(8)

    companion object {
        const val LOG_DIR = "log"
        const val DATA_DIR = "data"
        const val FOODS = "$DATA_DIR/foods.json"
        const val SETTINGS = "$DATA_DIR/settings.json"
        const val EXPORT_DIR = "export"
        val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

        fun dayPath(date: LocalDate) = "$LOG_DIR/$date.json"
        fun weekStart(d: LocalDate): LocalDate = d.minusDays((d.dayOfWeek.value - DayOfWeek.MONDAY.value).toLong())

        private fun csv(s: String) =
            if (s.any { it == ',' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s

        private fun servingsText(s: Double) = if (s % 1.0 == 0.0) s.toInt().toString() else s.toString()
    }
}
