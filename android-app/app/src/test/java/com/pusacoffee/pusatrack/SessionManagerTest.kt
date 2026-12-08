package com.pusacoffee.pusatrack

import com.pusacoffee.pusatrack.data.local.SessionManager
import com.pusacoffee.pusatrack.data.model.User
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SessionManagerTest {

    @Before
    fun setUp() {
        SessionManager.resetForTesting()
    }

    @After
    fun tearDown() {
        SessionManager.resetForTesting()
    }

    @Test
    fun freshProcess_startsLoggedOutWithNoUserTokenOrPendingNotification() {
        assertFalse(SessionManager.isLoggedIn())
        assertNull(SessionManager.getActiveUser())
        assertNull(SessionManager.getActiveToken())
        assertNull(SessionManager.currentUser.value)
        assertNull(SessionManager.authToken.value)
        assertFalse(SessionManager.pendingOpenNotifications)
    }

    @Test
    fun saveInMemorySession_keepsSessionAliveUntilCleared() {
        val user = User(
            userId = 1,
            username = "natashya",
            fullName = "Natashya Rosario",
            isActive = true
        )

        SessionManager.saveInMemorySession(user, token = "bearer-demo-token")

        assertTrue(SessionManager.isLoggedIn())
        assertEquals(user, SessionManager.getActiveUser())
        assertEquals("bearer-demo-token", SessionManager.getActiveToken())
        assertEquals(user, SessionManager.currentUser.value)

        // Updating the same user's profile preserves existing auth token
        val updatedUser = user.copy(fullName = "Natashya R.", username = "natashya_btp")
        SessionManager.saveInMemorySession(updatedUser)
        assertEquals("natashya_btp", SessionManager.getActiveUser()?.username)
        assertEquals("bearer-demo-token", SessionManager.getActiveToken())

        // Clearing session wipes active user and token
        SessionManager.clearInMemorySession()
        assertFalse(SessionManager.isLoggedIn())
        assertNull(SessionManager.getActiveUser())
        assertNull(SessionManager.getActiveToken())
    }

    @Test
    fun inactiveOrBlankUsernameUser_isNotTreatedAsLoggedIn() {
        val inactiveUser = User(
            userId = 2,
            username = "afdal",
            fullName = "Afdal",
            isActive = false
        )
        SessionManager.saveInMemorySession(inactiveUser)
        assertFalse(SessionManager.isLoggedIn())
        assertNull(SessionManager.getActiveUser())

        val blankUsernameUser = User(
            userId = 3,
            username = "   ",
            fullName = "Empty User",
            isActive = true
        )
        SessionManager.saveInMemorySession(blankUsernameUser)
        assertFalse(SessionManager.isLoggedIn())
    }

    @Test
    fun pendingOpenNotifications_isConsumedOnceAndResetToFalse() {
        assertFalse(SessionManager.consumePendingOpenNotifications())

        SessionManager.pendingOpenNotifications = true
        assertTrue(SessionManager.pendingOpenNotifications)

        assertTrue(SessionManager.consumePendingOpenNotifications())
        assertFalse(SessionManager.pendingOpenNotifications)
        assertFalse(SessionManager.consumePendingOpenNotifications())
    }
}
