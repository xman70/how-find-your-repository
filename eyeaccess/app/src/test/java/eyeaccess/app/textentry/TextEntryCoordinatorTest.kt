package eyeaccess.app.textentry

import eyeaccess.core.model.TextEntryRequest
import eyeaccess.core.model.TextEntryResult
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** The TextEntryRequester port as the app implements it (ARCHITECTURE §10). */
class TextEntryCoordinatorTest {

    private val coordinator = TextEntryCoordinator()

    @Test
    fun theKeyboardsResultEndsTheRequest() = runBlocking {
        val request = TextEntryRequest(label = "Message", initialText = "hi")
        val answer = async { coordinator.requestText(request) }
        yield()
        val pending = coordinator.current.value!!
        assertSame(request, pending.request)
        coordinator.finish(pending, TextEntryResult.Done("hello"))
        assertEquals(TextEntryResult.Done("hello"), answer.await())
        assertNull(coordinator.current.value)
    }

    @Test
    fun onlyTheFirstResultCounts() = runBlocking {
        val answer = async { coordinator.requestText(TextEntryRequest(label = "Search")) }
        yield()
        val pending = coordinator.current.value!!
        coordinator.finish(pending, TextEntryResult.Cancelled)
        coordinator.finish(pending, TextEntryResult.Done("late"))
        assertEquals(TextEntryResult.Cancelled, answer.await())
    }

    @Test
    fun aNewRequestCancelsTheOpenOne() = runBlocking {
        val first = async { coordinator.requestText(TextEntryRequest(label = "First")) }
        yield()
        val second = async { coordinator.requestText(TextEntryRequest(label = "Second")) }
        yield()
        assertEquals(TextEntryResult.Cancelled, first.await())
        val pending = coordinator.current.value!!
        assertEquals("Second", pending.request.label)
        coordinator.finish(pending, TextEntryResult.Done("two"))
        assertEquals(TextEntryResult.Done("two"), second.await())
        assertNull(coordinator.current.value)
    }

    @Test
    fun aCancelledCallerClosesTheKeyboard() = runBlocking {
        val caller = launch { coordinator.requestText(TextEntryRequest(label = "Message")) }
        yield()
        assertEquals("Message", coordinator.current.value!!.request.label)
        caller.cancelAndJoin()
        assertNull(coordinator.current.value)
    }

    @Test
    fun cancelCurrentCancelsTheOpenRequest() = runBlocking {
        val answer = async { coordinator.requestText(TextEntryRequest(label = "Address")) }
        yield()
        coordinator.cancelCurrent()
        assertEquals(TextEntryResult.Cancelled, answer.await())
        assertNull(coordinator.current.value)
        coordinator.cancelCurrent() // nothing open: does nothing
    }

    @Test
    fun aPendingRequestRevealsNoText() {
        val pending = TextEntryCoordinator.Pending(TextEntryRequest(label = "Password", initialText = "secret"))
        assertEquals(false, pending.toString().contains("secret"))
    }
}
