package com.lifecare.lis

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ApiErrorMessageTest {
    @Test fun showsFieldValidationFromServer() {
        assertEquals("Email address must be a valid email address.", apiErrorMessage("""{"message":"Validation failed","errors":{"email":"Email address must be a valid email address."}}"""))
    }

    @Test fun fallsBackToServerMessage() {
        assertEquals("Please try again.", apiErrorMessage("""{"message":"Please try again."}"""))
        assertEquals("", apiErrorMessage("not json"))
    }
}
