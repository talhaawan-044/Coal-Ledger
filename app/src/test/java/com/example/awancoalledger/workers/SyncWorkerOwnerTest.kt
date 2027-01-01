package com.example.awancoalledger.workers

import org.junit.Assert.assertFalse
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
}
