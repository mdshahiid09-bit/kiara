package com.flexiblesoftware.kiara

import com.flexiblesoftware.kiara.update.ApkSecurityVerifier
import com.flexiblesoftware.kiara.update.ApkVerificationInput
import com.flexiblesoftware.kiara.update.ApkVerificationResult
import org.junit.Assert.assertTrue
import org.junit.Test

class ApkSecurityVerifierTest {
    private val validInput = ApkVerificationInput(
        expectedPackageId = "com.flexiblesoftware.kiara",
        expectedSha256 = "abc123def456",
        expectedSigningCertSha256 = "AA:BB:CC",
        installedVersionCode = 1,
        candidateVersionCode = 2,
        candidatePackageId = "com.flexiblesoftware.kiara",
        actualFileSha256 = "abc123def456",
        candidateSigningCertSha256 = "AA:BB:CC",
        installedSigningCertSha256 = "AA:BB:CC"
    )

    @Test
    fun acceptsValidSignedUpgrade() {
        assertTrue(ApkSecurityVerifier.validate(validInput) is ApkVerificationResult.Verified)
    }

    @Test
    fun rejectsSha256Mismatch() {
        val res = ApkSecurityVerifier.validate(validInput.copy(actualFileSha256 = "tampered"))
        assertTrue(res is ApkVerificationResult.Rejected)
    }

    @Test
    fun rejectsWrongPackageId() {
        val res = ApkSecurityVerifier.validate(validInput.copy(candidatePackageId = "com.other.app"))
        assertTrue(res is ApkVerificationResult.Rejected)
    }

    @Test
    fun rejectsDowngrade() {
        val res = ApkSecurityVerifier.validate(validInput.copy(candidateVersionCode = 1))
        assertTrue(res is ApkVerificationResult.Rejected)
    }

    @Test
    fun rejectsSigningCertMismatch() {
        val res = ApkSecurityVerifier.validate(validInput.copy(candidateSigningCertSha256 = "FF:EE:DD"))
        assertTrue(res is ApkVerificationResult.Rejected)
    }
}
