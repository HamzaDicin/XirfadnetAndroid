package com.xirfadnet.app.core.load

import com.xirfadnet.app.core.result.AppError
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.result.orNotFound
import com.xirfadnet.app.core.ui.UiText
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** One thing a page loads: shown from the phone first, refreshed while someone looks at it, never lost to an error. */
class LoaderTest {
    private val online = MutableStateFlow(true)
    private val changes = Changes()
    private val offline = AppResult.Failure(AppError(ErrorKind.Network, UiText.Raw("offline")))
    private val refused = AppResult.Failure(AppError(ErrorKind.Forbidden, UiText.Raw("no")))

    private class Copy(var value: String? = null) : Saved<String> {
        override suspend fun read() = value
        override suspend fun write(value: String) {
            this.value = value
        }
    }

    private var fetches = 0

    private fun TestScope.loader(saved: Copy? = null, seen: String? = null, fetch: suspend (Int) -> AppResult<String>) = Loader(
        scope = backgroundScope,
        online = online,
        changes = changes,
        topics = setOf(Topic.Jobs),
        saved = saved,
        seen = seen,
        clock = testScheduler.timeSource,
        worker = StandardTestDispatcher(testScheduler),
    ) { fetch(++fetches) }

    /** Someone opens the page; cancel the job to leave it. */
    private fun TestScope.look(loader: Loader<String>): Job = backgroundScope.launch { loader.state.collect {} }.also { runCurrent() }

    @Test fun `nothing is loaded before someone looks`() = runTest {
        loader { AppResult.Success("a") }
        advanceTimeBy(1.minutes)
        assertEquals(0, fetches)
    }

    @Test fun `the saved copy is shown while the server is still answering, then replaced and saved`() = runTest {
        val copy = Copy("old")
        val loader = loader(copy) {
            delay(8.seconds)
            AppResult.Success("new")
        }
        look(loader)
        assertEquals(Loaded("old", loading = true), loader.state.value)
        advanceTimeBy(9.seconds)
        assertEquals(Loaded("new", loading = false), loader.state.value)
        assertEquals("new", copy.value)
    }

    @Test fun `what the list already showed is there at once`() = runTest {
        val loader = loader(seen = "from the list") {
            delay(8.seconds)
            AppResult.Success("new")
        }
        assertEquals("from the list", loader.state.value.value)
        look(loader)
        advanceTimeBy(9.seconds)
        assertEquals("new", loader.state.value.value)
    }

    @Test fun `a failed refresh keeps what is shown and says what went wrong`() = runTest {
        val loader = loader { n -> if (n == 1) AppResult.Success("a") else offline }
        look(loader)
        loader.refresh()
        runCurrent()
        assertEquals(Loaded("a", loading = false, error = offline.error), loader.state.value)
    }

    @Test fun `a saved copy is not shown to someone the server refuses`() = runTest {
        val loader = loader(Copy("old")) { refused }
        look(loader)
        assertEquals(Loaded(null, loading = false, error = refused.error), loader.state.value)
    }

    @Test fun `what no longer exists is not shown any more`() = runTest {
        val loader = loader(Copy("a deleted job")) { AppResult.Success<String?>(null).orNotFound() }
        look(loader)
        assertNull(loader.state.value.value)
        assertEquals(ErrorKind.NotFound, loader.state.value.error?.kind)
    }

    @Test fun `coming back to the page loads again only what is older than half a minute`() = runTest {
        val loader = loader { AppResult.Success("$it") }
        look(loader).cancel()
        advanceTimeBy(10.seconds)
        look(loader).cancel()
        assertEquals(1, fetches)
        advanceTimeBy(31.seconds)
        look(loader)
        assertEquals("2", loader.state.value.value)
    }

    @Test fun `coming back after a failure tries again at once`() = runTest {
        val loader = loader { n -> if (n == 1) offline else AppResult.Success("a") }
        look(loader).cancel()
        look(loader)
        assertEquals(Loaded("a", loading = false), loader.state.value)
    }

    @Test fun `when the network comes back, what failed is loaded without a tap`() = runTest {
        val loader = loader { if (online.value) AppResult.Success("a") else offline }
        online.value = false
        look(loader)
        assertEquals(offline.error, loader.state.value.error)
        online.value = true
        runCurrent()
        assertEquals(Loaded("a", loading = false), loader.state.value)
    }

    @Test fun `when the server can be reached again, what failed or is old is loaded without a tap`() = runTest {
        val loader = loader { n -> if (n == 1) offline else AppResult.Success("$n") }
        look(loader)
        changes.connected()
        runCurrent()
        assertEquals(Loaded("2", loading = false), loader.state.value)
        changes.connected()
        runCurrent()
        assertEquals("it has just been loaded", 2, fetches)
        advanceTimeBy(31.seconds)
        changes.connected()
        runCurrent()
        assertEquals("3", loader.state.value.value)
    }

    @Test fun `a change made elsewhere is loaded at once, or when the page is opened again`() = runTest {
        val loader = loader { AppResult.Success("$it") }
        val page = look(loader)
        changes.announce(Topic.Jobs)
        runCurrent()
        assertEquals("2", loader.state.value.value)
        changes.announce(Topic.Inbox)
        runCurrent()
        assertEquals("another topic changes nothing here", 2, fetches)
        page.cancel()
        changes.announce(Topic.Jobs)
        runCurrent()
        assertEquals(2, fetches)
        look(loader)
        assertEquals("3", loader.state.value.value)
    }

    @Test fun `an answer from before a change does not replace the one after it`() = runTest {
        val loader = loader { n ->
            delay(if (n == 1) 20.seconds else 1.seconds)
            AppResult.Success("$n")
        }
        look(loader)
        changes.announce(Topic.Jobs)
        advanceTimeBy(30.seconds)
        assertEquals("2", loader.state.value.value)
    }

    @Test fun `changes that keep coming do not hold back the answer`() = runTest {
        val loader = loader { n ->
            delay(3.seconds)
            AppResult.Success("$n")
        }
        look(loader)
        repeat(3) {
            advanceTimeBy(1.seconds)
            changes.announce(Topic.Jobs)
        }
        runCurrent()
        assertEquals("the first answer shows, and what changed meanwhile is asked for", Loaded("1", loading = true), loader.state.value)
        advanceTimeBy(4.seconds)
        assertEquals("once is enough", Loaded("2", loading = false), loader.state.value)
        assertEquals(2, fetches)
    }

    @Test fun `what changed while nobody looks any more is loaded when somebody does`() = runTest {
        val loader = loader { n ->
            delay(3.seconds)
            AppResult.Success("$n")
        }
        val page = look(loader)
        page.cancel()
        changes.announce(Topic.Jobs)
        advanceTimeBy(20.seconds)
        assertEquals(1, fetches)
        look(loader)
        assertEquals(2, fetches)
    }

    @Test fun `asking twice while loading sends one request`() = runTest {
        val loader = loader {
            delay(5.seconds)
            AppResult.Success("a")
        }
        look(loader)
        loader.refresh()
        loader.refresh()
        advanceTimeBy(10.seconds)
        assertEquals(1, fetches)
    }

    @Test fun `a change shown before the server confirms it is kept and saved`() = runTest {
        val copy = Copy()
        val loader = loader(copy) { AppResult.Success("a") }
        look(loader)
        loader.update { "$it!" }
        runCurrent()
        assertEquals("a!", loader.state.value.value)
        assertEquals("a!", copy.value)
        assertNull(loader.state.value.error)
    }

    @Test fun `what the user changes shows at once, and an answer from before does not undo it`() = runTest {
        val copy = Copy("off")
        val loader = loader(copy) {
            delay(8.seconds)
            AppResult.Success("off")
        }
        look(loader)
        val change = async {
            loader.change({ "on" }) {
                delay(20.seconds)
                AppResult.Success(Unit)
            }
        }
        runCurrent()
        assertEquals("on", loader.state.value.value)
        advanceTimeBy(9.seconds)
        assertEquals(Loaded("on", loading = false), loader.state.value)
        assertEquals("only what the server has confirmed is saved", "off", copy.value)
        advanceTimeBy(12.seconds)
        assertEquals(AppResult.Success(Unit), change.await())
        assertEquals("on" to "on", loader.state.value.value to copy.value)
    }

    @Test fun `a refused change is taken back, and nothing that came meanwhile`() = runTest {
        val loader = loader { AppResult.Success("$it") }
        look(loader)
        val change = async {
            loader.change({ "$it!" }) {
                delay(5.seconds)
                refused
            }
        }
        runCurrent()
        assertEquals("1!", loader.state.value.value)
        loader.refresh()
        runCurrent()
        assertEquals("2!", loader.state.value.value)
        advanceTimeBy(6.seconds)
        assertEquals("2", loader.state.value.value)
        assertEquals(refused, change.await())
    }

    @Test fun `of two changes only the refused one is taken back`() = runTest {
        val loader = loader { AppResult.Success("") }
        look(loader)
        launch {
            loader.change({ "$it first" }) {
                delay(5.seconds)
                offline
            }
        }
        launch {
            loader.change({ "$it second" }) {
                delay(3.seconds)
                AppResult.Success(Unit)
            }
        }
        advanceTimeBy(1.seconds)
        assertEquals(" first second", loader.state.value.value)
        advanceTimeBy(5.seconds)
        assertEquals(" second", loader.state.value.value)
    }
}
