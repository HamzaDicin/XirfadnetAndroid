package com.xirfadnet.app.data.market

import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.Tender
import com.xirfadnet.app.data.model.WorkerSummary
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Rows the public lists have loaded since the app was started: the page of a job, a worker or a tender opens with
 * them at once and loads the rest behind it. Only in memory, and only the latest ones.
 */
@Singleton
class Seen @Inject constructor() {
    val jobs = Rows<Job> { it.id }
    val workers = Rows<WorkerSummary> { it.id }
    val tenders = Rows<Tender> { it.id }

    class Rows<T : Any> internal constructor(private val id: (T) -> String) {
        private val latest = LinkedHashMap<String, T>()

        @Synchronized
        operator fun get(id: String): T? = latest[id]

        @Synchronized
        internal fun add(rows: List<T>) {
            rows.forEach {
                latest.remove(id(it))
                latest[id(it)] = it
            }
            val old = latest.keys.take((latest.size - LIMIT).coerceAtLeast(0))
            latest.keys.removeAll(old.toSet())
        }
    }

    private companion object {
        const val LIMIT = 300
    }
}
