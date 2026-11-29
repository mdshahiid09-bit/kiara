# Termux to GitHub Actions Deployment Guide (`mdshahiid09-bit/kiara`)

This guide assumes your Termux environment already has `git` and `gh` (GitHub CLI) authenticated. No re-login steps are needed unless an explicit auth error occurs. Never run Gradle builds locally on your phone — GitHub Actions builds and signs every APK in the cloud.

## 1. Locate & Enter the Extracted Project Root
After extracting `KIARA-Android-v1.0.0.zip` in your Android File Manager (usually under `/sdcard/Download/`):

```bash
termux-setup-storage   # skip if ~/storage already exists
cd ~/storage/downloads
ls -la
```

Inspect the extracted directory to make sure you enter the folder that directly contains `settings.gradle.kts` and `app/`:

```bash
# If extracted directly as KIARA-Android:
cd KIARA-Android
# Verify you are in the Gradle root:
ls settings.gradle.kts app/build.gradle.kts .github/workflows/android-ci.yml
```

*(If your File Manager created an extra wrapper folder like `KIARA-Android-v1.0.0/KIARA-Android`, run `cd KIARA-Android-v1.0.0/KIARA-Android`.)*

## 2. Copy to Termux Home (Recommended for Clean Git Permissions)
Android shared storage (`/sdcard`) sometimes blocks executable file permissions. Copying to Termux home keeps `git` fast and clean:

```bash
cp -r . ~/kiara-project
cd ~/kiara-project
```

## 3. Initialize Git & Create the Public Repository `mdshahiid09-bit/kiara`
```bash
git init -b main
git add .
git commit -m "Initial commit: KIARA v1.0.0"

# Create public GitHub repo and push immediately
gh repo create mdshahiid09-bit/kiara --public --source=. --remote=origin --push
```

*(If the repo `mdshahiid09-bit/kiara` already exists on GitHub, run instead:)*
```bash
git remote add origin https://github.com/mdshahiid09-bit/kiara.git
git push -u origin main
```

## 4. Trigger & Monitor the Debug APK Build Workflow
Pushing to `main` automatically starts **KIARA Android CI (Debug APK & Tests)**. You can also trigger it manually:

```bash
gh workflow run android-ci.yml -R mdshahiid09-bit/kiara
gh run list -R mdshahiid09-bit/kiara --limit 5
gh run watch -R mdshahiid09-bit/kiara
```

If a run fails, inspect the exact error logs:
```bash
gh run view --log-failed -R mdshahiid09-bit/kiara
```

## 5. Download the Built Debug APK to Your Phone
Once the CI run succeeds (`completed / success`):

```bash
mkdir -p ~/storage/downloads/KIARA-APKs
gh run download -R mdshahiid09-bit/kiara -n KIARA-v1.0.0-debug-apk -D ~/storage/downloads/KIARA-APKs
ls -la ~/storage/downloads/KIARA-APKs
```

Open your Android File Manager → `Download/KIARA-APKs` → tap `app-debug.apk` to install and test on your phone!

## 6. Publishing a Signed Release (`v1.0.1`, `v1.1.0`, etc.)
After configuring your permanent signing secrets once (see `KEYSTORE_AND_SIGNING.md`):

```bash
gh workflow run android-release.yml -R mdshahiid09-bit/kiara   -f version_name=1.0.1   -f version_code=2   -f mandatory=true   -f changelog="New features and improvements."
```

KIARA's in-app Forced Update Manager will automatically detect the new GitHub Release, download the APK, verify SHA-256 + signing certificate, and launch Android's Package Installer.
