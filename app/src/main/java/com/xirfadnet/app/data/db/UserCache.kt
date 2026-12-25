package com.xirfadnet.app.data.db

import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.data.model.Inbox
import com.xirfadnet.app.data.model.MyApplication
import com.xirfadnet.app.data.model.MyJob
import com.xirfadnet.app.data.model.Profile
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline copies of the signed-in user's own lists (my jobs, my applications, conversations),
 * kept as JSON in the `cached_json` table. A list is saved each time it loads; when the network
 * is down the last copy is shown instead of an error (the offline banner says it may be old).
 * Server refusals (RLS, suspension…) are never hidden by the cache. Everything is removed when
 * the user signs out.
 */
@Singleton
class UserCache @Inject constructor(private val dao: UserCacheDao, private val json: Json) {
    /** A cached list: its key holds the user id, so one user never sees another's copy. */
    class Entry<T> internal constructor(val key: String, val serializer: KSerializer<T>)

    fun profile(userId: String) = Entry("$PREFIX$userId:profile", Profile.serializer())
    fun myJobs(userId: String) = Entry("$PREFIX$userId:myJobs", ListSerializer(MyJob.serializer()))
    fun myApplications(userId: String) = Entry("$PREFIX$userId:myApplications", ListSerializer(MyApplication.serializer()))
    fun inbox(userId: String) = Entry("$PREFIX$userId:inbox", Inbox.serializer())

    /** Runs [fetch]; saves a success, and answers a network failure with the saved copy when there is one. */
    suspend fun <T> load(entry: Entry<T>, fetch: suspend () -> AppResult<T>): AppResult<T> =
        when (val r = fetch()) {
            is AppResult.Success -> {
                save(entry, r.value)
                r
            }
            is AppResult.Failure -> if (r.error.kind == ErrorKind.Network) get(entry)?.let { AppResult.Success(it) } ?: r else r
        }

    suspend fun <T> get(entry: Entry<T>): T? =
        dao.get(entry.key)?.let { row -> runCatching { json.decodeFromString(entry.serializer, row.json) }.getOrNull() }

    suspend fun <T> save(entry: Entry<T>, value: T) {
        dao.put(CachedJson(entry.key, json.encodeToString(entry.serializer, value), System.currentTimeMillis()))
    }

    /** Called on sign-out: the next person on this phone starts empty. */
    suspend fun clear() = dao.deletePrefix(PREFIX)

    private companion object {
        const val PREFIX = "user:"
    }
}
