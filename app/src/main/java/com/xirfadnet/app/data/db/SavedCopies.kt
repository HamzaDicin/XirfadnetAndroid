package com.xirfadnet.app.data.db

import com.xirfadnet.app.core.load.Saved
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.data.messaging.Unsent
import com.xirfadnet.app.data.model.AdminDocument
import com.xirfadnet.app.data.model.AdminReport
import com.xirfadnet.app.data.model.AdminReview
import com.xirfadnet.app.data.model.AdminStats
import com.xirfadnet.app.data.model.AdminTender
import com.xirfadnet.app.data.model.AdminUser
import com.xirfadnet.app.data.model.AppNotification
import com.xirfadnet.app.data.model.Applicant
import com.xirfadnet.app.data.model.ContactMessage
import com.xirfadnet.app.data.model.Conversation
import com.xirfadnet.app.data.model.DocStatus
import com.xirfadnet.app.data.model.EmployerProfile
import com.xirfadnet.app.data.model.Inbox
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.ManagedTender
import com.xirfadnet.app.data.model.Message
import com.xirfadnet.app.data.model.MyApplication
import com.xirfadnet.app.data.model.MyBid
import com.xirfadnet.app.data.model.MyJob
import com.xirfadnet.app.data.model.MyTender
import com.xirfadnet.app.data.model.NamedRow
import com.xirfadnet.app.data.model.NamedTable
import com.xirfadnet.app.data.model.Profile
import com.xirfadnet.app.data.model.PublicStats
import com.xirfadnet.app.data.model.ReportStatus
import com.xirfadnet.app.data.model.ReviewTab
import com.xirfadnet.app.data.model.Tender
import com.xirfadnet.app.data.model.TenderTab
import com.xirfadnet.app.data.model.TradeCount
import com.xirfadnet.app.data.model.VerificationDocument
import com.xirfadnet.app.data.model.WorkerProfileData
import com.xirfadnet.app.data.model.WorkerSummary
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/** One JSON document of the `cached_json` table. A document this version of the app cannot read counts as none. */
private class JsonCopy<T>(
    private val dao: UserCacheDao,
    private val json: Json,
    private val key: String,
    private val serializer: KSerializer<T>,
) : Saved<T> {
    override suspend fun read(): T? = dao.get(key)?.let { row -> runCatching { json.decodeFromString(serializer, row.json) }.getOrNull() }

    override suspend fun write(value: T) = dao.put(CachedJson(key, json.encodeToString(serializer, value), System.currentTimeMillis()))
}

/** What the logged-in user saw last. Everything is removed when the user signs out. */
@Singleton
class UserCache @Inject constructor(private val dao: UserCacheDao, private val json: Json) {
    fun of(userId: String) = UserCopies(dao, json, "$PREFIX$userId:")

    /** Runs [fetch]; saves a success, and answers a network failure with the saved copy when there is one. */
    suspend fun <T> load(copy: Saved<T>, fetch: suspend () -> AppResult<T>): AppResult<T> =
        when (val r = fetch()) {
            is AppResult.Success -> r.also { copy.write(it.value) }
            is AppResult.Failure -> if (r.error.kind == ErrorKind.Network) copy.read()?.let { AppResult.Success(it) } ?: r else r
        }

    /** Called on sign-out: the next person on this phone starts empty. */
    suspend fun clear() = dao.deletePrefix(PREFIX)

    private companion object {
        const val PREFIX = "user:"
    }
}

/**
 * The copies of one user, so that their pages are there at once and also without a network. The [prefix] holds the
 * user's id: one user never sees another's copy.
 */
class UserCopies internal constructor(private val dao: UserCacheDao, private val json: Json, private val prefix: String) {
    val profile: Saved<Profile> = copy("profile", Profile.serializer())
    val workerProfile: Saved<WorkerProfileData> = copy("workerProfile", WorkerProfileData.serializer())
    val employerProfile: Saved<EmployerProfile> = copy("employerProfile", EmployerProfile.serializer())
    val documents: Saved<List<VerificationDocument>> = copy("documents", ListSerializer(VerificationDocument.serializer()))
    val myJobs: Saved<List<MyJob>> = copy("myJobs", ListSerializer(MyJob.serializer()))
    val myApplications: Saved<List<MyApplication>> = copy("myApplications", ListSerializer(MyApplication.serializer()))
    val favourites: Saved<List<WorkerSummary>> = copy("favourites", ListSerializer(WorkerSummary.serializer()))
    val favouritesCount: Saved<Long> = copy("favouritesCount", Long.serializer())
    val inbox: Saved<Inbox> = copy("inbox", Inbox.serializer())
    val notifications: Saved<List<AppNotification>> = copy("notifications", ListSerializer(AppNotification.serializer()))

    val myTenders: Saved<List<MyTender>> = copy("myTenders", ListSerializer(MyTender.serializer()))
    val myQuotes: Saved<List<MyBid>> = copy("myQuotes", ListSerializer(MyBid.serializer()))

    fun suggestedJobs(trade: Int): Saved<List<Job>> = copy("suggestedJobs:$trade", ListSerializer(Job.serializer()))
    fun applicants(jobId: String): Saved<List<Applicant>> = copy("applicants:$jobId", ListSerializer(Applicant.serializer()))

    /** One of the user's own tenders with the quotes for it. */
    fun managedTender(token: String): Saved<ManagedTender> = copy("managedTender:$token", ManagedTender.serializer())

    fun messages(conversationId: String): Saved<List<Message>> = copy("messages:$conversationId", ListSerializer(Message.serializer()))

    /** What the user has written and the server does not have yet. */
    val unsent: Saved<List<Unsent>> = copy("unsent", ListSerializer(Unsent.serializer()))

    /** A conversation as the list of them has it. */
    fun conversation(id: String): Saved<Conversation> = object : Saved<Conversation> {
        override suspend fun read() = inbox.read()?.conversations?.firstOrNull { it.id == id }
        override suspend fun write(value: Conversation) = Unit
    }

    // What an admin saw last of the admin area: the figures and the beginning of the lists

    val adminStats: Saved<AdminStats> = copy("admin:stats", AdminStats.serializer())
    val pendingTenders: Saved<Int> = copy("admin:pendingTenders", Int.serializer())
    val allUsers: Saved<List<AdminUser>> = copy("admin:users", ListSerializer(AdminUser.serializer()))
    val allJobs: Saved<List<Job>> = copy("admin:jobs", ListSerializer(Job.serializer()))
    val contactMessages: Saved<List<ContactMessage>> = copy("admin:contact", ListSerializer(ContactMessage.serializer()))
    fun allDocuments(status: DocStatus): Saved<List<AdminDocument>> = copy("admin:documents:$status", ListSerializer(AdminDocument.serializer()))
    fun allTenders(tab: TenderTab): Saved<List<AdminTender>> = copy("admin:tenders:$tab", ListSerializer(AdminTender.serializer()))
    fun reports(status: ReportStatus): Saved<List<AdminReport>> = copy("admin:reports:$status", ListSerializer(AdminReport.serializer()))
    fun reviews(tab: ReviewTab): Saved<List<AdminReview>> = copy("admin:reviews:$tab", ListSerializer(AdminReview.serializer()))
    fun named(table: NamedTable): Saved<List<NamedRow>> = copy("admin:${table.table}", ListSerializer(NamedRow.serializer()))

    private fun <T> copy(name: String, serializer: KSerializer<T>): Saved<T> = JsonCopy(dao, json, prefix + name, serializer)
}

/** What anyone may see: the home page and the beginning of the public lists. Never holds phone numbers. */
@Singleton
class PublicCache @Inject constructor(private val dao: UserCacheDao, private val json: Json) {
    val stats: Saved<PublicStats> = copy("stats", PublicStats.serializer())
    val tradeCounts: Saved<List<TradeCount>> = copy("tradeCounts", ListSerializer(TradeCount.serializer()))
    val latestJobs: Saved<List<Job>> = copy("latestJobs", ListSerializer(Job.serializer()))
    val featuredWorkers: Saved<List<WorkerSummary>> = copy("featuredWorkers", ListSerializer(WorkerSummary.serializer()))
    val latestTenders: Saved<List<Tender>> = copy("latestTenders", ListSerializer(Tender.serializer()))

    /** The lists as they open, without filters. */
    val jobs: Saved<List<Job>> = copy("jobs", ListSerializer(Job.serializer()))
    val workers: Saved<List<WorkerSummary>> = copy("workers", ListSerializer(WorkerSummary.serializer()))
    val tenders: Saved<List<Tender>> = copy("tenders", ListSerializer(Tender.serializer()))

    private fun <T> copy(name: String, serializer: KSerializer<T>): Saved<T> = JsonCopy(dao, json, "public:$name", serializer)
}
