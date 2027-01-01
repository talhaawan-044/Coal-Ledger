package com.example.awancoalledger.workers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncWorkerOwnerTest {
    @Test fun allowsOnlyMatchingActiveOwner() {
        assertTrue(matchesSyncOwner("user-a", "user-a"))
    }

    @Test fun rejectsMissingOrMismatchedOwner() {
        assertFalse(matchesSyncOwner(null, "user-a"))
        assertFalse(matchesSyncOwner("", "user-a"))
        assertFalse(matchesSyncOwner("user-a", "user-b"))
        assertFalse(matchesSyncOwner("user-a", null))
        assertFalse(matchesSyncOwner("", ""))
    }

    @Test fun preservesCloudImageWhenLocalFileMissingAndNotCleared() {
        assertNull(resolveImageBase64ForSync(localBase64 = null, explicitlyCleared = false))
        assertNull(resolveImageBase64ForSync(localBase64 = "", explicitlyCleared = false))
    }

    @Test fun uploadsLocalImageWhenPresent() {
        assertEquals("abc123", resolveImageBase64ForSync(localBase64 = "abc123", explicitlyCleared = false))
        assertEquals("abc123", resolveImageBase64ForSync(localBase64 = "abc123", explicitlyCleared = true))
    }

    @Test fun clearsCloudImageOnlyWhenExplicitlyCleared() {
        assertEquals("", resolveImageBase64ForSync(localBase64 = null, explicitlyCleared = true))
        assertEquals("", resolveImageBase64ForSync(localBase64 = "", explicitlyCleared = true))
    }
}
