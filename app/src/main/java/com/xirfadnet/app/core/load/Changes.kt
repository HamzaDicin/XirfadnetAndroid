package com.xirfadnet.app.core.load

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/** Things several pages show. */
enum class Topic {
    Profile, Jobs, Applications, Applicants, Favourites, Documents, Tenders, Notifications,

    /** The list of conversations and what is unread in it. */
    Inbox,

    /** The messages of the conversations: some may have been missed. */
    Messages,

    /** What only admins see: all users, reports, reviews, and what was written to the contact form. */
    Users, Reports, Reviews, Contact,
}

/**
 * Says that something was changed (a job closed, an application sent, a message received), so that every page
 * showing it loads it again: at once when it is on screen, otherwise when it is opened the next time.
 */
@Singleton
class Changes @Inject constructor() {
    private val versions = Topic.entries.associateWith { MutableStateFlow(0) }

    private val _returns = MutableStateFlow(0)

    /** Counts how often the connection to the server was made; meanwhile, something may be missing or old. */
    internal val returns: StateFlow<Int> = _returns.asStateFlow()

    /** The server can be reached. */
    fun connected() = _returns.update { it + 1 }

    fun announce(vararg topics: Topic) = announce(topics.toSet())

    fun announce(topics: Set<Topic>) = topics.forEach { topic -> versions.getValue(topic).update { it + 1 } }

    internal fun version(topics: Set<Topic>): Int = topics.sumOf { versions.getValue(it).value }

    internal fun versions(topics: Set<Topic>): Flow<Int> =
        if (topics.isEmpty()) MutableStateFlow(0) else combine(topics.map { versions.getValue(it) }) { it.sum() }.distinctUntilChanged()
}
