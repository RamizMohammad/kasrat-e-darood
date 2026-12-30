import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.google.services)
    // Sends R8's mapping file with every release build, so crash reports show real names.
    alias(libs.plugins.firebase.crashlytics)
}

// ── Secrets ────────────────────────────────────────────────────────────────
// Read from <project root>/secrets.properties (git-ignored), falling back to
// environment variables of the same name (for CI). Copy
// secrets.properties.example to secrets.properties and fill it in.
val secrets = Properties().apply {
    val file = rootProject.file("secrets.properties")
    if (file.isFile) file.inputStream().use { load(it) }
}

fun secret(name: String): String? =
    (secrets.getProperty(name) ?: System.getenv(name))?.trim()?.takeIf { it.isNotEmpty() }

fun requireSecret(name: String): String = secret(name) ?: throw GradleException(
    "Missing $name. Add it to secrets.properties (see secrets.properties.example) " +
        "or set it as an environment variable."
)

/** A base URL as a Java string literal, always ending in "/" (Retrofit needs it). */
fun urlField(name: String): String = "\"" + requireSecret(name).trimEnd('/') + "/\""

android {
    namespace = "in.mohammad.ramiz.islamic.kasrat_e_darrod"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "in.mohammad.ramiz.islamic.kasrat_e_darrod"
        minSdk = 31
        targetSdk = 36
        versionCode = 13
        versionName = "3.2.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Server addresses come from secrets.properties, not the source code.
        buildConfigField("String", "API_BASE_URL", urlField("API_BASE_URL"))
        buildConfigField("String", "ALADHAN_BASE_URL", urlField("ALADHAN_BASE_URL"))

        // TLS pins for the API host (SPKI SHA-256, comma-separated). Default:
        // all four Let's Encrypt roots (ISRG Root X1, X2 and the 2026 "Generation Y"
        // roots YR, YE), so renewing the server certificate never breaks the app.
        // A phone that trusts YR / YE itself never sees X1 / X2 in the chain.
        // "off" disables pinning. Only release builds pin (see ApiClient).
        val pins = secret("API_CERT_PINS")
            ?: listOf(
                "sha256/C5+lpZ7tcVwmwQIMcRtPbsQtWLABXhQzejna0wHFr8M=",   // ISRG Root X1
                "sha256/diGVwiVYbubAI3RW4hB9xU8e/CH2GnkuvVFZE8zmgzI=",   // ISRG Root X2
                "sha256/fk6IOKit1ild5647BH06ujSIq5XbCgqlbYl6ANhhi88=",   // Root YR
                "sha256/sCkq5UWXjg+7mKu9lMhhYF5bGLsy7VI/UNW3tccdR7w=",   // Root YE
            ).joinToString(",")
        buildConfigField("String", "API_CERT_PINS", "\"" + pins + "\"")
        // SHA-256 of the release signing certificate ("AA:BB:..."). When set,
        // a copy re-signed by someone else (a modded APK) refuses to run.
        buildConfigField("String", "RELEASE_CERT_SHA256", "\"" + (secret("RELEASE_CERT_SHA256") ?: "") + "\"")
    }

    // Release signing, only when the keystore details are in secrets.properties.
    val releaseStore = secret("RELEASE_STORE_FILE")
    if (releaseStore != null) {
        signingConfigs {
            create("release") {
                storeFile = rootProject.file(releaseStore)
                storePassword = requireSecret("RELEASE_STORE_PASSWORD")
                keyAlias = requireSecret("RELEASE_KEY_ALIAS")
                keyPassword = requireSecret("RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            // Debug builds report nothing, so the numbers are only about real use.
            // MONITOR_DEBUG=true in secrets.properties turns it on, to see it working.
            buildConfigField("boolean", "MONITOR", (secret("MONITOR_DEBUG") == "true").toString())
        }
        release {
            buildConfigField("boolean", "MONITOR", "true")
            if (releaseStore != null) signingConfig = signingConfigs.getByName("release")
            // R8: shrink + obfuscate release builds. Keep rules for the
            // Gson DTOs live in src/main/keepRules/rules.keep.
            optimization {
                enable = true
            }
        }
    }
    bundle {
        // The language is picked inside the app. With language splits Play installs only
        // the phone's own languages, so Hindi / Urdu would stay in English.
        language { enableSplit = false }
    }
    buildFeatures {
        viewBinding = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)
    // Swipe between the bottom-bar tabs (MainActivity).
    implementation("androidx.viewpager2:viewpager2:1.1.0")
    implementation(libs.core.splashscreen)

    // UI
    implementation(libs.recyclerview)
    implementation(libs.swiperefreshlayout)
    implementation(libs.fragment)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.lifecycle.livedata)
    implementation(libs.glide)

    // Counts kept on the phone (Room) and sent when there is internet (WorkManager)
    implementation(libs.room.runtime)
    annotationProcessor(libs.room.compiler)
    implementation(libs.work.runtime)

    // Networking
    implementation(libs.retrofit)
    implementation(libs.retrofit.gson)
    implementation(libs.okhttp.logging)

    // Google Sign-In
    implementation(libs.play.services.auth)

    // Firebase Cloud Messaging (push notifications)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)

    // How the app is doing (monitor/Monitor). Firebase's Release Monitoring page needs these and no
    // SDK of its own. No Performance Gradle plugin: it would send addresses with invite codes in them.
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.crashlytics)
    implementation(libs.firebase.perf)

    // Google Play: is this the real app (security/PlayIntegrity), and updates without leaving it (update/AppUpdates)
    implementation(libs.play.integrity)
    implementation(libs.play.app.update)

    // Image cropping (profile photo)

    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}