package com.xirfadnet.app.ui.admin

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.result.getOrNull
import com.xirfadnet.app.core.result.onFailure
import com.xirfadnet.app.core.result.onSuccess
import com.xirfadnet.app.core.result.runCatchingApp
import com.xirfadnet.app.core.result.toError
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.data.model.AdminTender
import com.xirfadnet.app.data.model.AdminUser
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.PayType
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.ui.components.Intents
import com.xirfadnet.app.ui.components.label
import com.xirfadnet.app.ui.tenders.statusLabel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

    /** Writes [table] to a file, with the words in the language of [context]. Earlier exports are deleted. */
    fun write(context: Context, table: CsvTable): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        return File(dir, fileName(table.kind)).apply { writeText(table.content(context), Charsets.UTF_8) }
    }

    /** Lets the user choose what to do with the file (the app's "download"). */
    fun share(context: Context, file: File, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, file.name)
            clipData = ClipData.newRawUri(file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        Intents.start(context) { context.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

/** What goes into a CSV file. Cells that are [UiText] are words such as "Yes", in the language of the app. */
data class CsvTable(val kind: String, val headers: List<UiText>, val rows: List<List<Any?>>) {
    fun content(context: Context): String =
        Csv.build(headers.map { it.resolve(context) }, rows.map { r -> r.map { (it as? UiText)?.resolve(context) ?: it?.toString() } })
}

/** The export of a whole list, one at a time. What is [ready] waits until the page is shown: only then it can be handed over. */
class CsvExport(private val scope: CoroutineScope, private val refused: (UiText) -> Unit) {
    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private val _ready = MutableStateFlow<CsvTable?>(null)
    val ready: StateFlow<CsvTable?> = _ready.asStateFlow()

    fun start(make: suspend () -> AppResult<CsvTable>) {
        if (_running.value) return
        _running.value = true
        scope.launch {
            make().onSuccess { _ready.value = it }.onFailure { refused(it.message) }
            _running.value = false
        }
    }

    /** Writes the file. On a phone without any room left that fails, and it is not the network that is to blame. */
    suspend fun write(context: Context, table: CsvTable): File? =
        runCatchingApp({ ErrorKind.Generic.toError() }) { withContext(Dispatchers.IO) { Csv.write(context, table) } }
            .onFailure { refused(it.message) }.getOrNull()

    fun done() {
        _ready.value = null
    }
}

/** Hands a finished export over to another app. */
@Composable
fun ShareCsv(csv: CsvExport) {
    val context = LocalContext.current
    val title = stringResource(R.string.app_adminExportReady)
    val ready by csv.ready.collectAsStateWithLifecycle()
    LaunchedEffect(ready) {
        val table = ready ?: return@LaunchedEffect
        csv.write(context, table)?.let { Csv.share(context, it, title) }
        csv.done()
    }
}

private fun headers(@StringRes vararg names: Int): List<UiText> = names.map { UiText.Res(it) }

private fun yesNo(value: Boolean): UiText = UiText.Res(if (value) R.string.common_yes else R.string.common_no)

/** The columns of the website's Users.tsx. */
fun usersCsv(users: List<AdminUser>, names: ReferenceData, lang: AppLanguage) = CsvTable(
    "users",
    headers(
        R.string.admin_csv_id, R.string.admin_csv_name, R.string.admin_csv_email, R.string.admin_csv_role, R.string.admin_csv_phone,
        R.string.admin_csv_whatsapp, R.string.admin_csv_location, R.string.admin_csv_verified, R.string.admin_csv_suspended,
        R.string.admin_csv_joined, R.string.admin_csv_lastLogin,
    ),
    users.map { u ->
        listOf(
            u.id, u.fullName, u.login, UiText.Res(u.role.label), u.phone, u.whatsapp, names.locationName(u.locationId, lang),
            yesNo(u.isVerified), yesNo(u.isSuspended), u.createdAt, u.lastSignInAt,
        )
    },
)

/** The columns of the website's AdminJobs.tsx. */
fun jobsCsv(jobs: List<Job>, names: ReferenceData, lang: AppLanguage) = CsvTable(
    "jobs",
    headers(
        R.string.admin_csv_id, R.string.jobForm_title, R.string.jobForm_trade, R.string.jobForm_location, R.string.admin_csv_employer,
        R.string.jobForm_workersNeeded, R.string.jobForm_payType, R.string.admin_csv_payDjf, R.string.jobForm_startDate, R.string.jobForm_status,
        R.string.admin_csv_approved, R.string.admin_csv_created,
    ),
    jobs.map { j ->
        listOf(
            j.id, j.title, names.tradeName(j.tradeId, lang), names.locationName(j.locationId, lang), j.employer.adminName(), j.workersNeeded,
            UiText.Res(if (j.payType == PayType.Daily) R.string.jobs_payDaily else R.string.jobs_payFixed), j.payAmount, j.startDate,
            UiText.Res(j.status.label), yesNo(j.isApproved), j.createdAt,
        )
    },
)

/** The columns of the website's AdminTenders.tsx. */
fun tendersCsv(tenders: List<AdminTender>, names: ReferenceData, lang: AppLanguage) = CsvTable(
    "tenders",
    headers(
        R.string.admin_csv_id, R.string.tenders_fTitle, R.string.tenders_fTrade, R.string.jobForm_location, R.string.tenders_fBudgetMin,
        R.string.tenders_fBudgetMax, R.string.tenders_fDeadline, R.string.admin_csv_name, R.string.admin_csv_phone, R.string.admin_csv_email,
        R.string.jobForm_status, R.string.admin_csv_approved, R.string.tenders_quotes, R.string.admin_csv_created,
    ),
    tenders.map { t ->
        listOf(
            t.id, t.title, names.tradeName(t.tradeId, lang), names.locationName(t.locationId, lang), t.budgetMin, t.budgetMax, t.deadline,
            t.contactName, t.contactPhone, t.contactEmail, UiText.Res(statusLabel(t.status)), yesNo(t.isApproved), t.bidCount, t.createdAt,
        )
    },
)
