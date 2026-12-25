package com.xirfadnet.app.testing

import com.xirfadnet.app.core.load.Changes
import com.xirfadnet.app.core.load.Loaders
import com.xirfadnet.app.core.ui.Notices
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.db.PublicCache
import com.xirfadnet.app.data.db.UserCache
import com.xirfadnet.app.data.db.UserCacheDao
import com.xirfadnet.app.data.model.Location
import com.xirfadnet.app.data.model.Trade
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.data.supabase.SupabaseModule
import com.xirfadnet.app.ui.PageTools
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.testTimeSource

/** The app's loaders on the test's clock. */
fun TestScope.loaders(online: StateFlow<Boolean> = MutableStateFlow(true), changes: Changes = Changes()) =
    Loaders(online, changes, testTimeSource, StandardTestDispatcher(testScheduler))

/** Someone has the page with these states open. */
fun TestScope.look(vararg states: Flow<*>) {
    states.forEach { state -> backgroundScope.launch { state.collect {} } }
    runCurrent()
}

/** What the pages are made with. */
fun TestScope.pageTools(auth: AuthRepository, cache: UserCache = userCache(), changes: Changes = Changes(), notices: Notices = Notices()) =
    PageTools(auth, reference(), loaders(changes = changes), cache, changes, notices)

fun publicCache(dao: UserCacheDao = FakeUserCacheDao()) = PublicCache(dao, SupabaseModule.json())

/** Two trades and two places. */
fun reference(): ReferenceRepository = mockk(relaxed = true) {
    every { data } returns flowOf(
        ReferenceData(
            trades = listOf(Trade(1, nameFr = "Maçon", nameEn = "Mason", nameAr = "بنّاء"), Trade(3, nameFr = "Plombier", nameEn = "Plumber")),
            locations = listOf(Location(1, nameFr = "Balbala", nameEn = "Balbala", nameAr = "بلبلة"), Location(2, nameFr = "Tadjourah")),
        ),
    )
}
