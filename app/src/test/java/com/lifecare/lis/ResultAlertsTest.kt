package com.lifecare.lis

import org.junit.Assert.assertEquals
import org.junit.Test

class ResultAlertsTest {
    @Test fun onlyNewCompletionsTriggerAlerts() {
        assertEquals(setOf("new"), newlyCompleted(setOf("old"), setOf("old", "new")))
        assertEquals(emptySet<String>(), newlyCompleted(setOf("old"), setOf("old")))
        assertEquals(emptySet<String>(), newlyCompleted(setOf("old"), emptySet()))
    }
}
