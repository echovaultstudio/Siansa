plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

// Siansa for Android TV and Google TV (issue #860): an app of its own, for the remote. On Google Play it's the same app as
// the phone's, app.siansa (issue #988): one store page, the TV bundle on Play's Android TV tracks, and Play gives TVs this
// one and phones theirs. Its version codes are apart from the phone's ([TV_CODES]), as Play needs every bundle of an app to
// have its own. It builds the phone app's code as it is (the server and library, mixes, the playback service and
// the audio engine) from app/src/main, and adds its own screens for the remote from tv/src/main. Nothing in app/ depends
// on this module, so the phone app builds and ships exactly as before.
val appVersion = rootProject.file("version.txt").readText().trim()
val buildNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
val shared = rootProject.file("app/src/main")
// Added to the TV's version codes so they never meet the phone's, which count CI's runs from 1 (issue #988).
val TV_CODES = 1_000_000_000

android {
    // The same namespace as the phone app: its code refers to app.siansa.R and app.siansa.BuildConfig.
    namespace = "app.siansa"
    compileSdk = 36
    ndkVersion = "27.0.12077973"

    defaultConfig {
        applicationId = "app.siansa"
        minSdk = 26
        targetSdk = 36
        versionCode = TV_CODES + buildNumber
        versionName = appVersion
        // Its own name in stores that list both builds of app.siansa together (the F-Droid repo), so the TV build of a
        // version isn't taken for the phone's (issue #1811). What's new reads only the numbers.
        versionNameSuffix = "-tv"
        // The TV app plays through the new audio engine (issue #826), the engine v1.0 brings to everyone.
        buildConfigField("boolean", "MIXER_ENGINE", "true")
        buildConfigField("boolean", "TV_APP", "true")
        // The number and branch of a test build, for About: only the dev build type below fills the branch in.
        buildConfigField("int", "BUILD_NUMBER", "$buildNumber")
        buildConfigField("String", "BUILD_BRANCH", "\"\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        val castReceiverId = (System.getenv("CAST_RECEIVER_ID")?.takeIf { it.isNotBlank() }
            ?: providers.gradleProperty("siansa.castReceiverId").orNull).orEmpty().filter { it.isLetterOrDigit() }
        buildConfigField("String", "CAST_RECEIVER_ID", "\"$castReceiverId\"")
    }

    sourceSets {
        getByName("main") {
            // The phone app's code and resources, then the TV's own. The TV's manifest is its own (tv/src/main).
            java.srcDirs(shared.resolve("java"), "src/main/java")
            res.srcDirs(shared.resolve("res"), "src/main/res")
        }
    }

    // The same key as the phone app (from CI's secrets); without one a release build is unsigned.
    val keystorePath = System.getenv("SIANSA_KEYSTORE")?.takeIf { it.isNotBlank() }
    signingConfigs {
        if (keystorePath != null) create("siansa") {
            storeFile = file(keystorePath)
            storePassword = System.getenv("SIANSA_KEYSTORE_PASSWORD").orEmpty()
            keyAlias = System.getenv("SIANSA_KEY_ALIAS")?.takeIf { it.isNotBlank() } ?: "siansa"
            keyPassword = System.getenv("SIANSA_KEY_PASSWORD").orEmpty()
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), rootProject.file("app/proguard-rules.pro"), "proguard-rules.pro")
            signingConfigs.findByName("siansa")?.let { signingConfig = it }
            ndk.debugSymbolLevel = "SYMBOL_TABLE"
        }
        debug {
            signingConfigs.findByName("siansa")?.let { signingConfig = it }
            // Apart from the phone app's own debug build.
            applicationIdSuffix = ".tv.debug"
        }
        // Siansa TV Dev: built from the dev branch (.github/workflows/tv-dev.yml), installed next to the TV app as
        // app.siansa.tv.dev, as before. Never sent to Google Play.
        create("dev") {
            initWith(getByName("release"))
            applicationIdSuffix = ".tv.dev"
            versionNameSuffix = "-dev"
            // The branch CI built it from; empty when built by hand.
            val branch = System.getenv("GITHUB_REF_NAME").orEmpty().filter { it.isLetterOrDigit() || it in "/-_.#+" }
            buildConfigField("String", "BUILD_BRANCH", "\"$branch\"")
            matchingFallbacks += "release"
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        checkReleaseBuilds = false
        // The phone app's code is linted in the app module; here only what the TV adds would be new.
        checkDependencies = false
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

// Material 3 is the Compose BOM's own (1.4), no longer held at 1.3.1.

dependencies {
    // The phone app's dependencies, at the same versions (see app/build.gradle.kts and issue #23).
    val composeBom = platform("androidx.compose:compose-bom:2026.06.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.core:core-ktx:1.18.0")
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.navigation:navigation-compose:2.9.8")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    // The colours taken from covers (ui/CoverPaint.kt): Material Color Utilities, in Kotlin. The plain JVM package: it has
    // no Android code, and the Android one asks for SDK 37 (issue #23).
    implementation("com.materialkolor:material-color-utilities-jvm:6.1.0")

    implementation("androidx.media3:media3-exoplayer:1.9.0")
    implementation("androidx.media3:media3-exoplayer-hls:1.9.0")
    implementation("androidx.media3:media3-session:1.9.0")
    implementation("androidx.media3:media3-datasource-okhttp:1.9.0")
    implementation("androidx.media3:media3-database:1.9.0")
    implementation("androidx.media3:media3-cast:1.9.0")
    implementation("androidx.mediarouter:mediarouter:1.7.0")
    implementation("org.jellyfin.media3:media3-ffmpeg-decoder:1.9.0+1")
    // Guava comes in with Media3, at a version with a known fault (GHSA-xxph-c9ww-hj94, issue #1994). This asks for
    // the first release without it, until a Media3 that brings it by itself.
    constraints {
        implementation("com.google.guava:guava:33.8.0-android") {
            because("GHSA-xxph-c9ww-hj94 is fixed in 33.7.2")
        }
    }

    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")

    implementation("io.coil-kt.coil3:coil-compose:3.5.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.5.0")
    implementation("io.coil-kt.coil3:coil-gif:3.5.0")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

    // The TV's sign-in QR code (issue #860): ZXing's encoder only, plain Java with no Android parts.
    implementation("com.google.zxing:core:3.6.0")

    testImplementation("junit:junit:4.13.2")

    // The remote sweep (.github/workflows/tv-tests.yml) and the showcase screenshots (TvShowcaseTest, showcase.yml) on a
    // TV emulator (src/androidTest), at the phone app's versions.
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:rules:1.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// The words the app's own code writes to its log (log/LogCleaner.kt), as in the phone app.
val logWords = tasks.register<app.siansa.words.LogWords>("logWords") {
    sources.from(shared.resolve("java"), layout.projectDirectory.dir("src/main/java"))
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(logWords, app.siansa.words.LogWords::getOutputDir)
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        freeCompilerArgs.addAll(
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi",
            "-opt-in=androidx.compose.foundation.layout.ExperimentalLayoutApi",
        )
    }
}
