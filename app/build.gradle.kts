import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

val signingPropsFile = rootProject.file("signing.properties")
val signingProps = Properties().apply {
    if (signingPropsFile.exists()) {
        signingPropsFile.inputStream().use { load(it) }
    }
}

fun resolveSigningValue(envKey: String, propKey: String): String? {
    return System.getenv(envKey)?.takeIf { it.isNotBlank() }
        ?: signingProps.getProperty(propKey)?.takeIf { it.isNotBlank() }
}

val releaseKeystorePath = resolveSigningValue("KIARA_KEYSTORE_FILE", "storeFile")
val releaseKeystorePassword = resolveSigningValue("KIARA_KEYSTORE_PASSWORD", "storePassword")
val releaseKeyAlias = resolveSigningValue("KIARA_KEY_ALIAS", "keyAlias")
val releaseKeyPassword = resolveSigningValue("KIARA_KEY_PASSWORD", "keyPassword")
val hasReleaseSigning = !releaseKeystorePath.isNullOrBlank() &&
    !releaseKeystorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank() &&
    file(releaseKeystorePath).exists()

val githubOwner = System.getenv("KIARA_GITHUB_OWNER")?.takeIf { it.isNotBlank() } ?: "mdshahiid09-bit"
val githubRepo = System.getenv("KIARA_GITHUB_REPO")?.takeIf { it.isNotBlank() } ?: "kiara"

android {
    namespace = "com.flexiblesoftware.kiara"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.flexiblesoftware.kiara"
        minSdk = 26
        targetSdk = 35
        versionCode = (System.getenv("KIARA_VERSION_CODE")?.toIntOrNull()) ?: 1
        versionName = System.getenv("KIARA_VERSION_NAME")?.takeIf { it.isNotBlank() } ?: "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }

        buildConfigField("String", "DEFAULT_GITHUB_OWNER", "\"$githubOwner\"")
        buildConfigField("String", "DEFAULT_GITHUB_REPO", "\"$githubRepo\"")
        buildConfigField("String", "DEFAULT_GEMINI_LIVE_MODEL", "\"gemini-3.8-live\"")
        buildConfigField("String", "DEFAULT_CONVERSATION_LANGUAGE", "\"Hinglish\"")
        buildConfigField("String", "DEFAULT_CONVERSATION_LANG_CODE", "\"hi-en\"")
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseKeystorePath!!)
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// Fail release assembly cleanly if permanent signing credentials are missing
gradle.taskGraph.whenReady {
    val buildingRelease = allTasks.any {
        it.name.contains("assembleRelease", ignoreCase = true) ||
            it.name.contains("bundleRelease", ignoreCase = true)
    }
    if (buildingRelease && !hasReleaseSigning) {
        throw GradleException(
            "Release build blocked: Permanent KIARA release signing credentials are missing. " +
                "Configure KIARA_KEYSTORE_FILE, KIARA_KEYSTORE_PASSWORD, KIARA_KEY_ALIAS, and " +
                "KIARA_KEY_PASSWORD (see KEYSTORE_AND_SIGNING.md)."
        )
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.security.crypto)

    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.room.testing)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}
