package com.xirfadnet.app.ui.admin

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.xirfadnet.app.core.ui.UiText
import java.io.File
import java.time.LocalDate

/** downloadCsv() of the website: comma-separated, quoted when needed, with a BOM so Excel reads UTF-8. */
object Csv {
    private const val BOM = "\uFEFF"
    private val needsQuotes = Regex("[\",\n;]")

    fun escape(value: String?): String {
        val s = value.orEmpty()
        return if (needsQuotes.containsMatchIn(s)) "\"" + s.replace("\"", "\"\"") + "\"" else s
    }

    /** [headers] then one line per row; every row has one value per header. */
    fun build(headers: List<String>, rows: List<List<String?>>): String =
        BOM + (listOf(headers.joinToString(",") { escape(it) }) + rows.map { r -> r.joinToString(",") { escape(it) } }).joinToString("\n")

    /** "xirfadnet-users-2026-12-09.csv", as the website names its files. */
    fun fileName(kind: String, today: LocalDate = LocalDate.now()): String = "xirfadnet-$kind-$today.csv"

    /** Writes the file to cache/exports and opens the share sheet (the app's "download"). */
    fun share(context: Context, fileName: String, content: String, chooserTitle: String) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, fileName).apply { writeText(content, Charsets.UTF_8) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, fileName)
            clipData = ClipData.newRawUri(fileName, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, chooserTitle).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/**
 * An export built in the view model (it has the data); cells that are [UiText] (translated
 * labels such as "Yes") are resolved by the screen, which has the Context.
 */
data class CsvTable(val kind: String, val headers: List<UiText>, val rows: List<List<Any?>>) {
    fun content(context: Context): String =
        Csv.build(headers.map { it.resolve(context) }, rows.map { r -> r.map { (it as? UiText)?.resolve(context) ?: it?.toString() } })
}
