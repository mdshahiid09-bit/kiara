# Permanent Android Release Keystore & Signing Guide

KIARA (`com.flexiblesoftware.kiara`) requires **one permanent release keystore** for all production releases. Never generate a new key per build, and never commit `.jks` files or passwords to GitHub.

## 1. Generate Permanent Keystore (One-Time Setup in Termux)
Install OpenJDK in Termux if `keytool` is not installed (`pkg install openjdk-17`), then run:

```bash
bash scripts/generate_kiara_keystore.sh
```

Store a backup of `~/kiara-release.jks` and its passwords in a secure offline password manager / encrypted drive.

## 2. Upload Signing Secrets to GitHub Actions
Run these commands from Termux (values stay encrypted in GitHub Secrets):

```bash
base64 -w 0 ~/kiara-release.jks | gh secret set KIARA_KEYSTORE_BASE64 -R mdshahiid09-bit/kiara
gh secret set KIARA_KEY_ALIAS -b "kiara_release" -R mdshahiid09-bit/kiara
gh secret set KIARA_KEYSTORE_PASSWORD -R mdshahiid09-bit/kiara
gh secret set KIARA_KEY_PASSWORD -R mdshahiid09-bit/kiara
```

## 3. Fail-Safe Signing Guarantee
`app/build.gradle.kts` and `.github/workflows/android-release.yml` intentionally fail the release build if any signing secret is missing — an unsigned production APK will never be published.
