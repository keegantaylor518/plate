package com.keegantaylor.plate

import com.keegantaylor.plate.data.PlateFiles
import com.keegantaylor.plate.data.PlateStore
import com.thelightphone.sdk.EntryPoint
import com.thelightphone.sdk.LightEntryPoint
import com.thelightphone.sdk.LightFileShare
import com.thelightphone.sdk.LightJob
import com.thelightphone.sdk.LightJobHandler
import com.thelightphone.sdk.LightJobResult
import com.thelightphone.toolmanager.ClientLeafNode
import com.thelightphone.toolmanager.ClientToolManifest
import com.thelightphone.toolmanager.FileBrowserSpec
import com.thelightphone.toolmanager.JobSpec
import java.time.LocalDate

private class ShareFiles(private val share: LightFileShare) : PlateFiles {
    override fun read(path: String): String? = share.read(path) { it.readText() }

    // writeStream is atomic and bumps the modified time, which is what backups go by
    override fun write(path: String, text: String) = share.writeStream(path) { it.write(text.toByteArray()) }

    override fun list(dir: String): List<String> = share.list(dir).filter { it.isFile }.map { it.name }
}

/** One store per process, shared by every screen and the export job. */
object Plate {
    @Volatile
    private var instance: PlateStore? = null

    fun store(share: LightFileShare): PlateStore =
        instance ?: synchronized(this) {
            instance ?: PlateStore(ShareFiles(share)).also {
                com.keegantaylor.plate.debug.DebugSeed.seedIfEmpty(it) // debug-seed branch only
                instance = it
            }
        }

    internal fun reloadIfOpen() = instance?.reload()
}

private const val EXPORT_JOB = "export-csv"

@LightJob(EXPORT_JOB)
val exportCsv: LightJobHandler = { ctx, _ ->
    val name = "plate-${LocalDate.now()}.csv"
    val csv = Plate.store(ctx.fileShare).exportCsv()
    // the job's output has to live in the folder named after its key
    ctx.fileShare.write("$EXPORT_JOB/$name") { it.write(csv) }
    LightJobResult.Success(outputFilePath = name, message = "Exported every entry to $name.")
}

@EntryPoint
object PlateEntryPoint : LightEntryPoint {
    override fun getToolManagerManifest(): ClientToolManifest = ClientToolManifest(
        title = "Plate",
        roots = listOf(
            ClientLeafNode(FileBrowserSpec(label = "Daily log", path = PlateStore.LOG_DIR), canBeBackedUp = true),
            ClientLeafNode(FileBrowserSpec(label = "Foods and goals", path = PlateStore.DATA_DIR), canBeBackedUp = true),
            ClientLeafNode(
                JobSpec(
                    "Export CSV",
                    EXPORT_JOB,
                    headerText = "Every entry you've logged, one row each: date, time, name, servings, calories, protein, carbs and fat.",
                    buttonText = "Export",
                )
            ),
        ),
    )

    override suspend fun onToolManagerDataUpdate() {
        super.onToolManagerDataUpdate()
        Plate.reloadIfOpen()
    }
}
