# GitHub Actions Build & Release Pipelines

1. **`.github/workflows/android-ci.yml`** (Debug CI)
   - Triggers on every push to `main`, pull requests, and manual `workflow_dispatch`.
   - Uses JDK 17 + `gradle/actions/setup-gradle@v4` (Gradle 8.9).
   - Runs `gradle testDebugUnitTest assembleDebug` and uploads `KIARA-v1.0.0-debug-apk`.
2. **`.github/workflows/android-release.yml`** (Signed Production Release)
   - Triggers on `v*` git tags or manual `workflow_dispatch` with `version_name`, `version_code`, `mandatory`, and `changelog`.
   - Verifies all 4 signing secrets, builds signed `assembleRelease`, verifies `com.flexiblesoftware.kiara` via `aapt` and signing certificate via `apksigner`, generates `release-metadata.json` + `.sha256`, and publishes to GitHub Releases.
