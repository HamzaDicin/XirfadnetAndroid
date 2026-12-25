package com.xirfadnet.app.core.load

import android.os.SystemClock
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlin.time.AbstractLongTimeSource
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** Time since the phone was started, sleep included (the usual clock of the JVM stands still while the phone sleeps). */
object PhoneClock : AbstractLongTimeSource(DurationUnit.MILLISECONDS) {
    override fun read(): Long = SystemClock.elapsedRealtime()
}

/**
 * When to load: as the website, what a page shows is loaded again when the page is opened and it is older than
 * [FRESH_FOR]; also when it was changed, or when it is missing and the network or the server comes back.
 */
internal class LoadTimes(
    private val online: StateFlow<Boolean>,
    private val changes: Changes,
    private val topics: Set<Topic>,
    private val clock: TimeSource,
) {
    /** The last answer: when it came, and what it knew of. */
    class Answer(val at: TimeMark, val version: Int)

    /** Null when there is no answer yet or the last attempt failed. */
    var answer: Answer? = null
        private set

    fun version(): Int = changes.version(topics)

    fun loaded(version: Int) {
        answer = Answer(clock.markNow(), version)
    }

    fun missing() = restore(null)

    fun restore(answer: Answer?) {
        this.answer = answer
    }

    private fun isOld(): Boolean = answer.let { it == null || it.version != version() || it.at.elapsedNow() >= FRESH_FOR }

    /** Calls [load] whenever it is needed while somebody looks ([viewers] > 0). */
    suspend fun watch(viewers: StateFlow<Int>, load: () -> Unit) {
        viewers.map { it > 0 }.distinctUntilChanged().collectLatest { shown ->
            if (shown) merge(changes.versions(topics), online.drop(1).filter { it }, changes.returns.drop(1)).collect { if (isOld()) load() }
        }
    }

    private companion object {
        val FRESH_FOR = 30.seconds
    }
}
