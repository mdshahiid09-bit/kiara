# GitHub Releases In-App Forced Update System

KIARA checks `https://api.github.com/repos/mdshahiid09-bit/kiara/releases/latest` (editable in Settings).

## `release-metadata.json` Schema
Generated automatically by `android-release.yml`:
```json
{
  "versionName": "1.0.1",
  "versionCode": 2,
  "mandatory": true,
  "minSupportedVersionCode": 1,
  "changelog": "Release notes",
  "apkAssetName": "KIARA-v1.0.1-release.apk",
  "sha256": "<lowercase hex>",
  "packageId": "com.flexiblesoftware.kiara",
  "signingCertSha256": "<colon-separated uppercase hex>",
  "publishedAt": "2026-11-30T00:00:00Z"
}
```

## Security Verification Before Installer Handoff
`ApkSecurityVerifier` rejects any APK that fails:
1. Trusted SHA-256 checksum match.
2. Exact package ID (`com.flexiblesoftware.kiara`).
3. Anti-downgrade check (`candidateVersionCode > installedVersionCode`).
4. Signing certificate match against both release metadata and installed app signature.

Android requires manual user confirmation in the system Package Installer (`REQUEST_INSTALL_PACKAGES`). Silent installation is not possible on ordinary Android devices.
