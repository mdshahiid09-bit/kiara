package com.flexiblesoftware.kiara.update

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

data class ApkVerificationInput(
    val expectedPackageId: String = "com.flexiblesoftware.kiara",
    val expectedSha256: String,
    val expectedSigningCertSha256: String?,
    val installedVersionCode: Int,
    val candidateVersionCode: Int,
    val candidatePackageId: String,
    val actualFileSha256: String,
    val candidateSigningCertSha256: String?,
    val installedSigningCertSha256: String?
)

sealed interface ApkVerificationResult {
    data object Verified : ApkVerificationResult
    data class Rejected(val reason: String) : ApkVerificationResult
}

object ApkSecurityVerifier {
    const val REQUIRED_PACKAGE_ID = "com.flexiblesoftware.kiara"

    /** Pure validation logic — directly unit-testable without Android framework dependencies. */
    fun validate(input: ApkVerificationInput): ApkVerificationResult {
        if (input.candidatePackageId != REQUIRED_PACKAGE_ID || input.expectedPackageId != REQUIRED_PACKAGE_ID) {
            return ApkVerificationResult.Rejected("Package ID mismatch: expected $REQUIRED_PACKAGE_ID, found ${input.candidatePackageId}.")
        }
        if (input.candidateVersionCode <= input.installedVersionCode) {
            return ApkVerificationResult.Rejected("Downgrade or duplicate version blocked (installed=${input.installedVersionCode}, candidate=${input.candidateVersionCode}).")
        }
        if (input.expectedSha256.isBlank() || !input.actualFileSha256.equals(input.expectedSha256, ignoreCase = true)) {
            return ApkVerificationResult.Rejected("SHA-256 checksum mismatch! APK may be corrupted or tampered.")
        }
        if (!input.expectedSigningCertSha256.isNullOrBlank() &&
            !input.candidateSigningCertSha256.isNullOrBlank() &&
            !input.candidateSigningCertSha256.equals(input.expectedSigningCertSha256, ignoreCase = true)
        ) {
            return ApkVerificationResult.Rejected("Signing certificate does not match trusted release metadata.")
        }
        if (!input.installedSigningCertSha256.isNullOrBlank() &&
            !input.candidateSigningCertSha256.isNullOrBlank() &&
            !input.installedSigningCertSha256.equals(input.candidateSigningCertSha256, ignoreCase = true)
        ) {
            return ApkVerificationResult.Rejected("APK signing certificate does not match currently installed KIARA signing identity.")
        }
        return ApkVerificationResult.Verified
    }

    fun computeFileSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buf = ByteArray(8192)
            var read: Int
            while (fis.read(buf).also { read = it } != -1) {
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    @Suppress("DEPRECATION")
    fun verifyApkFile(
        context: Context,
        apkFile: File,
        expectedSha256: String,
        expectedSigningCertSha256: String?,
        installedVersionCode: Int
    ): ApkVerificationResult {
        if (!apkFile.exists() || apkFile.length() == 0L) {
            return ApkVerificationResult.Rejected("Downloaded APK file is missing or empty.")
        }
        val actualSha = computeFileSha256(apkFile)
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val archiveInfo = pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
            ?: return ApkVerificationResult.Rejected("Could not parse downloaded APK archive.")
        val candidatePkg = archiveInfo.packageName ?: ""
        val candidateVer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archiveInfo.longVersionCode.toInt()
        } else {
            archiveInfo.versionCode
        }
        val candidateCert = extractSigningSha256(archiveInfo)
        val installedInfo = runCatching { pm.getPackageInfo(context.packageName, flags) }.getOrNull()
        val installedCert = installedInfo?.let { extractSigningSha256(it) }

        return validate(
            ApkVerificationInput(
                expectedPackageId = REQUIRED_PACKAGE_ID,
                expectedSha256 = expectedSha256,
                expectedSigningCertSha256 = expectedSigningCertSha256,
                installedVersionCode = installedVersionCode,
                candidateVersionCode = candidateVer,
                candidatePackageId = candidatePkg,
                actualFileSha256 = actualSha,
                candidateSigningCertSha256 = candidateCert,
                installedSigningCertSha256 = installedCert
            )
        )
    }

    @Suppress("DEPRECATION")
    private fun extractSigningSha256(info: android.content.pm.PackageInfo): String? {
        val sigBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
        } else {
            info.signatures?.firstOrNull()?.toByteArray()
        } ?: return null
        val digest = MessageDigest.getInstance("SHA-256").digest(sigBytes)
        return digest.joinToString(":") { "%02X".format(it) }
    }
}
