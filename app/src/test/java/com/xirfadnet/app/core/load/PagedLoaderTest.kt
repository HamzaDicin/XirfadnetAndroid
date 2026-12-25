package com.xirfadnet.app.core.load

import com.xirfadnet.app.core.result.AppError
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.data.model.Page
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

/** A list that is loaded page by page, with a filter. */
class PagedLoaderTest {
    private val online = MutableStateFlow(true)
    private val changes = Changes()
    private val offline = AppResult.Failure(AppError(ErrorKind.Network, UiText.Raw("offline")))

    private data class Request(val filter: String, val offset: Int, val limit: Int)

    private val requests = mutableListOf<Request>()
    private val copies = mutableMapOf<String, List<String>>()

    /** The rows on the "server", per filter. */
    private val rows = mutableMapOf("" to (1..45).map { "job$it" }, "mason" to listOf("job3", "job7"))
    private var pause: suspend (Request) -> Unit = {}

    private fun TestScope.loader() = PagedLoader(
        scope = backgroundScope,
        online = online,
        changes = changes,
        topics = setOf(Topic.Jobs),
        filter = "",
        saved = { filter ->
            object : Saved<List<String>> {
                override suspend fun read() = copies[filter]
                override suspend fun write(value: List<String>) {
                    copies[filter] = value
                }
            }
        },
        pageSize = 20,
        key = { it },
        clock = testScheduler.timeSource,
        worker = StandardTestDispatcher(testScheduler),
    ) { filter, offset, limit ->
        val request = Request(filter, offset, limit)
        requests += request
        pause(request)
        val all = rows.getValue(filter)
        if (online.value) AppResult.Success(Page(all.drop(offset).take(limit), all.size.toLong())) else offline
    }

    private fun TestScope.look(loader: PagedLoader<String, String>): Job = backgroundScope.launch { loader.state.collect {} }.also { runCurrent() }

    @Test fun `pages follow each other until the end`() = runTest {
        val loader = loader()
        look(loader)
        assertEquals(20 to 45L, loader.state.value.items.size to loader.state.value.total)
        assertFalse(loader.state.value.end)
        repeat(2) {
            loader.more()
            runCurrent()
        }
        assertEquals(rows[""], loader.state.value.items)
        assertTrue(loader.state.value.end)
        loader.more()
        runCurrent()
        assertEquals("nothing is asked for after the end", 3, requests.size)
    }

    @Test fun `a row that moved to the next page is not shown twice, and none is skipped`() = runTest {
        val loader = loader()
        look(loader)
        rows[""] = listOf("new") + rows.getValue("")
        loader.more()
        runCurrent()
        val items = loader.state.value.items
        assertEquals("a repeated row would stop the app", items.distinct(), items)
        assertEquals((1..39).map { "job$it" }, items)
    }

    @Test fun `a page that fails can be asked for again and the list stays`() = runTest {
        val loader = loader()
        look(loader)
        online.value = false
        loader.more()
        runCurrent()
        assertEquals(offline.error, loader.state.value.moreError)
        assertEquals(20, loader.state.value.items.size)
        online.value = true
        loader.more()
        runCurrent()
        assertEquals(null to 40, loader.state.value.moreError to loader.state.value.items.size)
    }

    @Test fun `the saved first page is shown while the server is still answering`() = runTest {
        copies[""] = listOf("job1", "job2")
        pause = { delay(10.seconds) }
        val loader = loader()
        look(loader)
        assertEquals(listOf("job1", "job2"), loader.state.value.items)
        assertTrue(loader.state.value.loading)
        advanceTimeBy(11.seconds)
        assertEquals(20, loader.state.value.items.size)
        assertEquals(20, copies[""]?.size)
    }

    @Test fun `without a network the list stays and the error is known`() = runTest {
        copies[""] = listOf("job1")
        online.value = false
        val loader = loader()
        look(loader)
        assertEquals(listOf("job1"), loader.state.value.items)
        assertEquals(offline.error, loader.state.value.error)
        online.value = true
        runCurrent()
        assertEquals("loaded without a tap", 20, loader.state.value.items.size)
    }

    @Test fun `changes that keep coming do not hold back the list`() = runTest {
        pause = { delay(3.seconds) }
        val loader = loader()
        look(loader)
        repeat(3) {
            advanceTimeBy(1.seconds)
            changes.announce(Topic.Jobs)
        }
        runCurrent()
        assertEquals("the first answer shows", 20, loader.state.value.items.size)
        assertTrue("and what changed meanwhile is asked for", loader.state.value.loading)
        advanceTimeBy(4.seconds)
        assertFalse(loader.state.value.loading)
        assertEquals("once is enough", 2, requests.size)
    }

    @Test fun `the last filter wins, whatever the order of the answers`() = runTest {
        pause = { if (it.filter == "") delay(20.seconds) else delay(1.seconds) }
        val loader = loader()
        look(loader)
        loader.show("mason")
        advanceTimeBy(30.seconds)
        assertEquals(listOf("job3", "job7"), loader.state.value.items)
        assertEquals(2L, loader.state.value.total)
        assertTrue(loader.state.value.end)
    }

    @Test fun `going back to a filter shows its list at once`() = runTest {
        val loader = loader()
        look(loader)
        loader.show("mason")
        runCurrent()
        pause = { delay(20.seconds) }
        loader.show("")
        runCurrent()
        assertEquals(20, loader.state.value.items.size)
        assertEquals(45L, loader.state.value.total)
    }

    @Test fun `coming back later refreshes all that was loaded, in one request`() = runTest {
        val loader = loader()
        val page = look(loader)
        loader.more()
        runCurrent()
        page.cancel()
        advanceTimeBy(40.seconds)
        look(loader)
        assertEquals(Request("", 0, 40), requests.last())
        assertEquals("the place in the list is kept", 40, loader.state.value.items.size)
    }

    @Test fun `asking for more twice sends one request`() = runTest {
        val loader = loader()
        look(loader)
        pause = { delay(5.seconds) }
        loader.more()
        loader.more()
        runCurrent()
        assertTrue(loader.state.value.loadingMore)
        advanceTimeBy(6.seconds)
        assertEquals(2, requests.size)
    }

    @Test fun `an item the user removes is gone at once, stays away, and none of the next page is skipped`() = runTest {
        val loader = loader()
        look(loader)
        pause = { delay(8.seconds) }
        loader.refresh()
        val removal = async {
            loader.change({ items -> items - "job2" }) {
                delay(10.seconds)
                rows[""] = rows.getValue("") - "job2"
                AppResult.Success(Unit)
            }
        }
        runCurrent()
        assertFalse("job2" in loader.state.value.items)
        advanceTimeBy(9.seconds)
        assertFalse("the answer still had it", "job2" in loader.state.value.items)
        advanceTimeBy(2.seconds)
        removal.await()
        assertEquals(19 to 44L, loader.state.value.items.size to loader.state.value.total)
        assertFalse("job2" in copies.getValue(""))
        loader.more()
        advanceTimeBy(9.seconds)
        assertEquals(rows.getValue("").take(39), loader.state.value.items)
    }

    @Test fun `an item that could not be removed comes back to its place`() = runTest {
        val loader = loader()
        look(loader)
        val removal = async {
            loader.change({ items -> items - "job2" }) {
                delay(5.seconds)
                offline
            }
        }
        runCurrent()
        assertFalse("job2" in loader.state.value.items)
        assertEquals(offline, removal.await())
        assertEquals(rows.getValue("").take(20), loader.state.value.items)
    }

    @Test fun `what was changed shows in every list, also after another filter was chosen meanwhile`() = runTest {
        val loader = loader()
        look(loader)
        loader.show("mason")
        runCurrent()
        loader.show("")
        val removal = async {
            loader.change({ items -> items - "job3" }) {
                delay(5.seconds)
                AppResult.Success(Unit)
            }
        }
        runCurrent()
        loader.show("mason")
        runCurrent()
        assertEquals("it is on its way", listOf("job7"), loader.state.value.items)
        removal.await()
        assertEquals(listOf("job7") to 1L, loader.state.value.items to loader.state.value.total)
        loader.show("")
        assertFalse("job3" in loader.state.value.items)
        assertEquals(44L, loader.state.value.total)
        assertFalse("job3" in copies.getValue(""))
    }

    @Test fun `a change does not empty the copy of a list that is still being loaded`() = runTest {
        copies["mason"] = listOf("job7")
        val loader = loader()
        look(loader)
        pause = { delay(20.seconds) }
        val removal = async {
            loader.change({ items -> items - "job2" }) {
                delay(5.seconds)
                AppResult.Success(Unit)
            }
        }
        runCurrent()
        copies["mason"] = emptyList() // nothing to show yet
        loader.show("mason")
        runCurrent()
        copies["mason"] = listOf("job7")
        removal.await()
        assertEquals(listOf("job7"), copies["mason"])
    }

    @Test fun `what the server has confirmed already is changed in every list, as its filter wants it`() = runTest {
        val loader = loader()
        look(loader)
        loader.update { _, items -> items - "job1" }
        assertEquals(19 to 44L, loader.state.value.items.size to loader.state.value.total)
        assertFalse("job1" in copies.getValue(""))
        loader.show("mason")
        runCurrent()
        loader.update { filter, items -> if (filter == "") items - "job3" else items }
        assertEquals("this one keeps it", listOf("job3", "job7"), loader.state.value.items)
        loader.show("")
        assertEquals(18 to 43L, loader.state.value.items.size to loader.state.value.total)
        rows[""] = rows.getValue("") - setOf("job1", "job3")
        loader.more()
        runCurrent()
        assertEquals("none of the next page is skipped", rows.getValue("").take(38), loader.state.value.items)
    }
}
