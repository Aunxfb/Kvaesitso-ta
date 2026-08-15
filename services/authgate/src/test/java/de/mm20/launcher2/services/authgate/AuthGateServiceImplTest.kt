package de.mm20.launcher2.services.authgate

import de.mm20.launcher2.services.authgate.impl.AuthGateServiceImpl
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthGateServiceImplTest {

    private fun createService(
        timeoutMinutes: Int,
        clock: () -> Long,
    ) = AuthGateServiceImpl(
        sessionTimeout = flowOf(timeoutMinutes),
        gateLaunchEnabled = flowOf(false),
        authRequiredKeys = flowOf(emptySet()),
        setAuthRequiredAction = { _, _ -> },
        clock = clock,
    )

    @Test
    fun `isAuthorized always returns false when timeout is 0`() = runBlocking {
        var now = 0L
        val service = createService(timeoutMinutes = 0, clock = { now })

        service.markAuthorized()
        now = 1_000L
        assertFalse(service.isAuthorized())

        service.markAuthorized()
        now = 60_000L
        assertFalse(service.isAuthorized())
    }

    @Test
    fun `isAuthorized returns true within the timeout window`() = runBlocking {
        var now = 0L
        val service = createService(timeoutMinutes = 5, clock = { now })

        service.markAuthorized()
        now = 4 * 60_000L
        assertTrue(service.isAuthorized())

        now = 5 * 60_000L - 1L
        assertTrue(service.isAuthorized())
    }

    @Test
    fun `isAuthorized returns false after the timeout window`() = runBlocking {
        var now = 0L
        val service = createService(timeoutMinutes = 5, clock = { now })

        service.markAuthorized()
        now = 5 * 60_000L
        assertFalse(service.isAuthorized())

        now = 10 * 60_000L
        assertFalse(service.isAuthorized())
    }
}
