package com.xirfadnet.app.data.reference

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.data.db.AppDatabase
import com.xirfadnet.app.data.supabase.SupabaseModule
import com.xirfadnet.app.testing.FakeServer
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Trades, places and site settings: every page needs them, so they must arrive soon and stay on the phone. */
@RunWith(AndroidJUnit4::class)
class ReferenceRepositoryTest {
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
        .allowMainThreadQueries()
        .build()

    @After fun tearDown() = db.close()

    private suspend fun TestScope.repository(answer: suspend FakeServer.(table: String) -> FakeServer.Reply): ReferenceRepository {
        val server = FakeServer(this) { request -> answer(request.url.encodedPath.substringAfterLast('/')) }
        return ReferenceRepository(server.client(null), db.reference(), SupabaseModule.json())
    }

    private fun FakeServer.table(name: String) = when (name) {
        "trades" -> json("""[{"id":1,"name_fr":"Maçon"}]""")
        "locations" -> json("""[{"id":4,"name_fr":"Balbala"}]""")
        else -> json("""[{"id":1,"contact_email":"info@example.com"}]""")
    }

    @Test fun `the three lists are asked for at the same time`() = runTest(timeout = 10.seconds) {
        val reference = repository { name ->
            delay(4.seconds)
            table(name)
        }
        reference.keepCurrent()
        assertTrue("took ${testScheduler.currentTime} ms", testScheduler.currentTime < 8_000)
        assertEquals("Maçon", reference.trades.first().single().nameFr)
        assertEquals("info@example.com", reference.settings.first()?.contactEmail)
    }

    @Test fun `one that fails does not lose the others, and is asked for again`() = runTest(timeout = 10.seconds) {
        var broken = true
        val reference = repository { name -> if (name == "trades" && broken) json("{}", HttpStatusCode.InternalServerError) else table(name) }
        backgroundScope.launch { reference.keepCurrent() }
        assertEquals("Balbala", reference.locations.first { it.isNotEmpty() }.single().nameFr)
        broken = false
        assertEquals("Maçon", reference.trades.first { it.isNotEmpty() }.single().nameFr)
    }

    @Test fun `lists that have just been loaded are not asked for again`() = runTest(timeout = 10.seconds) {
        var asked = 0
        val reference = repository { name ->
            asked++
            table(name)
        }
        reference.keepCurrent()
        reference.keepCurrent()
        assertEquals(3, asked)
        reference.now = { System.currentTimeMillis() + 11.minutes.inWholeMilliseconds }
        reference.keepCurrent()
        assertEquals("after ten minutes they are", 6, asked)
    }

    @Test fun `without a network the last lists stay`() = runTest(timeout = 10.seconds) {
        var online = true
        val reference = repository { name -> if (online) table(name) else throw IOException("no network") }
        reference.keepCurrent()
        online = false
        backgroundScope.launch { reference.keepCurrent() }
        delay(30.seconds)
        assertEquals("Maçon", reference.trades.first().single().nameFr)
    }
}
