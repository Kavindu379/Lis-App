package com.lifecare.lis

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PatientApiConfigurationTest {
    @Test fun acceptsHttpsApiRoot() {
        assertTrue(PatientApi("https://example.org/api").configured)
    }
    @Test fun rejectsMissingOrInsecureConfiguration() {
        assertFalse(PatientApi("").configured)
        assertFalse(PatientApi("http://example.org/api").configured)
        assertFalse(PatientApi("https://user:password@example.org/api").configured)
        assertFalse(PatientApi("https://example.org/api?token=secret").configured)
    }
}
