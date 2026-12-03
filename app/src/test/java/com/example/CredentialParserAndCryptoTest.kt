package com.example

import com.example.data.model.CredentialCategory
import com.example.data.model.DetectionConfidence
import com.example.data.model.ScanSourceType
import com.example.scanner.CredentialParser
import com.example.security.PasswordStrengthLevel
import com.example.security.VaultCryptoManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CredentialParserAndCryptoTest {

    @Test
    fun parserExtractsMultiAccountDocumentAccurately() {
        val sampleOcr = """
            GitHub Enterprise
            Website: https://github.com/login
            Username: jared.dev@acme.io
            Password: Tr0ub4dor#99!

            Home Router Label
            SSID: StudioMesh-5G
            Security Key: CedarRiver842!
        """.trimIndent()

        val detected = CredentialParser.parseText(
            rawText = sampleOcr,
            sourceType = ScanSourceType.DOCUMENT_PDF,
            sourceLabel = "setup_sheet.pdf"
        )

        assertEquals(2, detected.size)

        val github = detected[0]
        assertEquals("GitHub", github.title)
        assertEquals("jared.dev@acme.io", github.username)
        assertEquals("Tr0ub4dor#99!", github.password)
        assertEquals("github.com", github.website)
        assertEquals(CredentialCategory.DEVELOPER, github.category)
        assertEquals(DetectionConfidence.HIGH, github.confidence)

        val wifi = detected[1]
        assertEquals("StudioMesh-5G", wifi.username)
        assertEquals("CedarRiver842!", wifi.password)
        assertEquals(CredentialCategory.WIFI, wifi.category)
        assertEquals(DetectionConfidence.HIGH, wifi.confidence)
    }

    @Test
    fun parserHandlesNextLineHeadersAndFiltersNoise() {
        val sampleScreenshot = """
            9:41 AM
            84%
            Chase Online Banking
            Sign In
            Username:
            alex.mercer@example.com
            Password:
            B@nkV4ult#2026
            Forgot Password?
        """.trimIndent()

        val detected = CredentialParser.parseText(
            rawText = sampleScreenshot,
            sourceType = ScanSourceType.GOOGLE_PHOTOS,
            sourceLabel = "Screenshot_2026.png"
        )

        assertEquals(1, detected.size)
        val rec = detected.first()
        assertEquals("alex.mercer@example.com", rec.username)
        assertEquals("B@nkV4ult#2026", rec.password)
        assertEquals(CredentialCategory.FINANCE, rec.category)
    }

    @Test
    fun aes256GcmEncryptsWithUniqueIvAndRoundTrips() {
        val crypto = VaultCryptoManager()
        val secret = "SuperSecret#Vault2026!"
        val cipher1 = crypto.encrypt(secret)
        val cipher2 = crypto.encrypt(secret)

        assertTrue(cipher1.startsWith("v1:"))
        assertNotEquals(secret, cipher1)
        assertNotEquals(cipher1, cipher2) // unique random 96-bit IV per encryption
        assertEquals(secret, crypto.decrypt(cipher1))
        assertEquals(secret, crypto.decrypt(cipher2))
    }

    @Test
    fun passwordStrengthAndGeneratorWorkCorrectly() {
        val weak = VaultCryptoManager.evaluatePasswordStrength("password")
        assertEquals(PasswordStrengthLevel.WEAK, weak.level)

        val crypto = VaultCryptoManager()
        val generated = crypto.generateStrongPassword(20)
        assertEquals(20, generated.length)
        val strongReport = VaultCryptoManager.evaluatePasswordStrength(generated)
        assertTrue(strongReport.level == PasswordStrengthLevel.STRONG || strongReport.level == PasswordStrengthLevel.FORTRESS)
    }

    @Test
    fun pinHashingVerifiesCorrectAndRejectsWrongPin() {
        val crypto = VaultCryptoManager()
        val (salt, hash) = crypto.hashPin("7492")
        assertNotEquals("7492", hash)
        assertTrue(crypto.verifyPin("7492", salt, hash))
        assertFalse(crypto.verifyPin("1234", salt, hash))
    }

    @Test
    fun cameraXOcrServiceReconstructsTwoColumnRouterAndLoginCard() {
        val positionedLines = listOf(
            com.example.scanner.PositionedOcrLine("Acme Corp Portal", left = 40, top = 20, right = 340, bottom = 56),
            com.example.scanner.PositionedOcrLine("Username", left = 40, top = 74, right = 180, bottom = 108),
            com.example.scanner.PositionedOcrLine("ops.lead@acmecorp.io", left = 240, top = 76, right = 540, bottom = 110),
            com.example.scanner.PositionedOcrLine("Password", left = 40, top = 122, right = 180, bottom = 156),
            com.example.scanner.PositionedOcrLine("V4ult!Ops2026#", left = 240, top = 124, right = 480, bottom = 158)
        )

        val reconstructed = com.example.scanner.CameraXOcrProcessingService
            .reconstructLayoutLines(positionedLines)
            .joinToString("\n")

        val parsed = CredentialParser.parseText(
            rawText = reconstructed,
            sourceType = ScanSourceType.CAMERA_SCAN,
            sourceLabel = "CameraX Document Scan"
        )

        assertEquals(1, parsed.size)
        val credential = parsed.first()
        assertEquals("ops.lead@acmecorp.io", credential.username)
        assertEquals("V4ult!Ops2026#", credential.password)
        assertEquals("acmecorp.io", credential.website)
        assertEquals(DetectionConfidence.HIGH, credential.confidence)
    }
}
