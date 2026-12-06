package com.lifecare.lis

internal fun requirePatientRole(role: String) {
    if (role != "PATIENT") {
        throw ApiException("This app is for patient accounts. Please use the web portal for staff accounts.")
    }
}
