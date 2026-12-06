package com.lifecare.lis

import org.junit.Assert.assertThrows
import org.junit.Test

class PatientRoleTest {
    @Test
    fun patientRoleIsAccepted() {
        requirePatientRole("PATIENT")
    }

    @Test
    fun staffAndMissingRolesAreRejected() {
        listOf("RECEPTIONIST", "TECHNICIAN", "ADMIN", "").forEach { role ->
            assertThrows(ApiException::class.java) { requirePatientRole(role) }
        }
    }
}
