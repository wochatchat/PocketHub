import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.pockethub"
    compileSdk = 34

    // Auto-increment version: read from version.properties (maintained by build script)
    val versionPropsFile = rootProject.file("version.properties")
    val (vCode, vName) = if (versionPropsFile.exists()) {
        val p = Properties().apply { load(versionPropsFile.inputStream()) }
        (p.getProperty("versionCode") ?: "1").toInt() to (p.getProperty("versionName") ?: "0.1.0")
    } else { 1 to "0.1.0" }

    defaultConfig {
        applicationId = "com.pockethub"
        minSdk = 26
        targetSdk = 34
        versionCode = vCode
        versionName = vName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }

        buildConfigField("String", "GITHUB_DEFAULT_CLIENT_ID", "\"\"")
        buildConfigField("String", "GITHUB_DEFAULT_CLIENT_SECRET", "\"\"")
        buildConfigField("String", "GITHUB_OAUTH_REDIRECT_URI", "\"pockethub://oauth/callback\"")
        buildConfigField("String", "GITHUB_API_BASE_URL", "\"https://api.github.com/\"")
        buildConfigField("String", "GITHUB_WEB_BASE_URL", "\"https://github.com/\"")

        // Ship only the locales the app actually localizes for — every other
        // translation in bundled libraries (androidx, google material) is
        // stripped from resources.arsc.
        resourceConfigurations += listOf("en", "zh", "zh-rCN", "zh-rTW")

        // Skip lint vital check during release — auto-signed CI, fails build on warnings
        lint {
            abortOnError = false
            checkReleaseBuilds = false
        }
    }

    packaging {
        // Dev-only kotlinx-coroutines debug agent metadata; useless in release.
        resources.excludes += "DebugProbesKt.bin"
    }

    // Signing inputs (v0.4.1 hardening, issue #29): the keystore no longer
    // lives in the repository. Sources, in order: environment variables
    // (exported by build.yml from repo secrets) → git-ignored
    // signing.properties (local builds). With neither, the release APK is
    // built unsigned instead of failing the build.
    val signingProps = Properties().apply {
        rootProject.file("signing.properties").takeIf { it.exists() }
            ?.inputStream()?.use { load(it) }
    }
    fun signingProp(key: String): String? = System.getenv(key) ?: signingProps.getProperty(key)

    signingConfigs {
        val storeFile = signingProp("STORE_FILE")?.let { rootProject.file(it) }
        val storePassword = signingProp("STORE_PASSWORD")
        val keyAlias = signingProp("KEY_ALIAS")
        val keyPassword = signingProp("KEY_PASSWORD")
        if (storeFile != null && storeFile.exists() && storePassword != null) {
            create("release") {
                this.storeFile = storeFile
                this.storePassword = storePassword
                this.keyAlias = keyAlias
                this.keyPassword = keyPassword
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            // R8 shrinker: dead code elimination + optimization + obfuscation.
            // Cuts the release APK by ~half (dex was 92% of its size).
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions { unitTests.isIncludeAndroidResources = true }
    packaging {
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    }
}

dependencies {
    testImplementation(libs.junit)
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:${libs.versions.coroutines.get()}")
    testImplementation("com.squareup.okhttp3:mockwebserver:${libs.versions.okhttp.get()}")
    testImplementation("com.squareup.okhttp3:okhttp-tls:${libs.versions.okhttp.get()}")
    testImplementation("org.robolectric:robolectric:4.13")
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    // Optional, explicitly dispatched README corpus evaluation settings.
    val markdownCorpusRound = providers.gradleProperty("markdownCorpusRound").orNull
    val markdownCorpusBaseline = providers.gradleProperty("markdownCorpusBaseline").orNull
    tasks.withType<Test>().configureEach {
        if (!markdownCorpusRound.isNullOrBlank()) environment("POCKETHUB_CORPUS_ROUND", markdownCorpusRound)
        if (!markdownCorpusBaseline.isNullOrBlank()) environment("POCKETHUB_CORPUS_BASELINE", markdownCorpusBaseline)
    }
    // AndroidX core
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.documentfile)

    // Compose (BOM-managed)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.animation)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // Navigation
    implementation(libs.androidx.navigation.compose)

    // Room
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // DataStore
    implementation(libs.androidx.datastore.preferences)

    // Browser (Custom Tabs for OAuth)
    implementation(libs.androidx.browser)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.hilt.work)
    ksp(libs.hilt.compiler)  // hilt-compiler also handles @HiltWorker

    // WorkManager
    implementation(libs.androidx.work.runtime.ktx)

    // Serialization
    implementation(libs.kotlinx.serialization.json)

    // Networking
    implementation(libs.okhttp)
    implementation(libs.okhttp.doh)
    implementation(libs.okhttp.logging)
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)

    // Image
    implementation(libs.coil.compose)
    implementation(libs.coil.svg)
    implementation(libs.coil.gif)

    // Coroutines
    implementation(libs.kotlinx.coroutines.android)

    // GitHub issue form templates (.github/ISSUE_TEMPLATE/*.yml)
    implementation("org.yaml:snakeyaml:2.2")
}
