package com.example

import com.example.ui.screens.ManualEntryValidator
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualEntryValidatorTest {

    @Test
    fun newManualEntryRequiresServiceUsernameAndPassword() {
        val allBlank = ManualEntryValidator.validate(
            serviceName = "   ",
            username = "",
            password = "",
            isEditingExisting = false
        )
        assertFalse(allBlank.isValid)
        assertTrue(allBlank.serviceError)
        assertTrue(allBlank.usernameError)
        assertTrue(allBlank.passwordError)

        val missingPassword = ManualEntryValidator.validate(
            serviceName = "GitHub",
            username = "dev@acme.io",
            password = "   ",
            isEditingExisting = false
        )
        assertFalse(missingPassword.isValid)
        assertFalse(missingPassword.serviceError)
        assertFalse(missingPassword.usernameError)
        assertTrue(missingPassword.passwordError)

        val validManual = ManualEntryValidator.validate(
            serviceName = "GitHub",
            username = "dev@acme.io",
            password = "Strong#Password123",
            isEditingExisting = false
        )
        assertTrue(validManual.isValid)
        assertFalse(validManual.serviceError)
        assertFalse(validManual.usernameError)
        assertFalse(validManual.passwordError)
    }

    @Test
    fun editingExistingRecordAllowsUsernameOnlyOcrRecord() {
        val validEdit = ManualEntryValidator.validate(
            serviceName = "Portal",
            username = "member@company.com",
            password = "",
            isEditingExisting = true
        )
        assertTrue(validEdit.isValid)
    }

    @Test
    fun quickTemplatesProvideCommonServices() {
        assertTrue(ManualEntryValidator.quickTemplates.any { it.serviceName == "GitHub" })
        assertTrue(ManualEntryValidator.quickTemplates.any { it.serviceName == "Home Wi-Fi" })
    }
}
