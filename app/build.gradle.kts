plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
    id("io.github.takahirom.roborazzi")
}

// The version people see comes from version.txt (e.g. 0.0.1beta). The hidden versionCode only has to
// grow with every build so a new APK installs over the old one.
val appVersion = rootProject.file("version.txt").readText().trim()
val buildNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

android {
    namespace = "app.siansa"
    compileSdk = 36
    // Extracting the FFmpeg decoder's symbols for the app bundle needs the NDK's objcopy (issue #519): the
    // version the Android Gradle Plugin 8.13 expects, installed by Gradle when it's missing.
    ndkVersion = "27.0.12077973"

    defaultConfig {
        applicationId = "app.siansa"
        minSdk = 26
        // Google Play takes updates only for apps targeting Android 16 (API 36) since 31 August 2026 (issue #494).
        targetSdk = 36
        versionCode = buildNumber
        versionName = appVersion
        testInstrumentationRunner = "app.siansa.SiansaTestRunner"
        // The new audio engine (issue #826): one output all players are mixed into. On for everyone from v1.0.
        buildConfigField("boolean", "MIXER_ENGINE", "true")
        // The TV app (issue #860, the tv module) builds the same code with this on; the phone app never does.
        buildConfigField("boolean", "TV_APP", "false")
        // The number and branch of a test build, for About: only the dev build type below fills the branch in.
        buildConfigField("int", "BUILD_NUMBER", "$buildNumber")
        buildConfigField("String", "BUILD_BRANCH", "\"\"")
        // Siansa's own TV screen while casting (issue #114, cast-receiver/): its Cast app id from the Google Cast
        // console, from CAST_RECEIVER_ID (CI fills it from the repository variable) or siansa.castReceiverId in
        // gradle.properties (for builds from source, such as F-Droid's). Empty: Google's standard TV screen.
        val castReceiverId = (System.getenv("CAST_RECEIVER_ID")?.takeIf { it.isNotBlank() }
            ?: providers.gradleProperty("siansa.castReceiverId").orNull).orEmpty().filter { it.isLetterOrDigit() }
        buildConfigField("String", "CAST_RECEIVER_ID", "\"$castReceiverId\"")
    }

    // The release key comes from outside the repository (public since #584): SIANSA_KEYSTORE (a path),
    // SIANSA_KEYSTORE_PASSWORD, SIANSA_KEY_ALIAS and SIANSA_KEY_PASSWORD, which CI fills from its secrets. Without
    // them a release build is unsigned and the debug build uses the debug key, so anyone can build from source.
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
            // R8 removes unused code and optimises the rest (Compose runs much smoother this way);
            // library code is renamed, Siansa's own names are kept so stack traces in the logs stay readable
            // (proguard-rules.pro, issue #1750).
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("siansa")?.let { signingConfig = it }
            // The FFmpeg decoder is native code: its symbols go into the app bundle, so Google Play can read a
            // crash or ANR in it (issue #519). SYMBOL_TABLE gives function names; the libraries come prebuilt, so
            // files and lines (FULL) aren't there to keep.
            ndk.debugSymbolLevel = "SYMBOL_TABLE"
        }
        debug {
            // The same key as the release when there is one, so a debug build installs over a release build.
            signingConfigs.findByName("siansa")?.let { signingConfig = it }
            // Which lines the unit tests reach (issue #1970): only when asked for with -Pcoverage, as
            // .github/workflows/coverage.yml does. Every other build and test run is as before.
            enableUnitTestCoverage = providers.gradleProperty("coverage").isPresent
        }
        // Siansa Dev (issue #824): a release build of a test branch, installed next to Siansa with its own app id,
        // name and purple icon (src/dev/res), so what's coming can be tried without touching the app in use.
        // Built by .github/workflows/dev-app.yml from the dev branch; never sent to F-Droid or Google Play.
        create("dev") {
            initWith(getByName("release"))
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            // The branch CI built it from; empty when built by hand.
            val branch = System.getenv("GITHUB_REF_NAME").orEmpty().filter { it.isLetterOrDigit() || it in "/-_.#+" }
            buildConfigField("String", "BUILD_BRANCH", "\"$branch\"")
            matchingFallbacks += "release"
        }
    }

    // An emulator Gradle starts by itself for the device tests (the standard image, so the app tour can take screenshots).
    testOptions {
        // Unit tests run on a plain JVM: Android calls they touch return defaults instead of failing.
        unitTests.isReturnDefaultValues = true
        // The screenshot tests (issue #710) draw with the app's real resources on Robolectric.
        unitTests.isIncludeAndroidResources = true
        // The usual 512 MB was all but full with every test in one run.
        unitTests.all { it.maxHeapSize = "1g" }
        // Robolectric fetches Android itself while the tests run: from Google's copy of Maven Central too (issue #749).
        unitTests.all { it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2") }
        managedDevices {
            localDevices {
                create("ciPhone") {
                    device = "Pixel 6"
                    apiLevel = 33
                    systemImageSource = "aosp"
                }
                // The Android the app targets (issue #494): used by the nightly run, so what changes for apps
                // targeting Android 16 (edge to edge, predictive back) is tested without a second emulator per run.
                create("android16") {
                    device = "Pixel 6"
                    apiLevel = 36
                    systemImageSource = "aosp"
                }
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Lint errors fail the build (CI shows each with its file and line); warnings are reported only.
    lint {
        abortOnError = true
        warningsAsErrors = false
        checkReleaseBuilds = false
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

// Material 3 is the Compose BOM's own (1.4), no longer held at 1.3.1.

dependencies {
    // Compose, core, navigation and Coil stay here until the move to Android SDK 37 and Android Gradle
    // Plugin 9: their newer releases need both (see the GitHub issue on that migration).
    val composeBom = platform("androidx.compose:compose-bom:2026.06.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.core:core-ktx:1.18.0")
    // Installs the startup profile (baseline-prof.txt) so Android compiles the app ahead of time.
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.navigation:navigation-compose:2.9.8")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    // The colours taken from covers (ui/CoverPaint.kt): Material Color Utilities, in Kotlin. The plain JVM package: it has
    // no Android code, and the Android one asks for SDK 37 (issue #23).
    implementation("com.materialkolor:material-color-utilities-jvm:6.1.0")

    // Media3 stays on the version the FFmpeg decoder below is built for (Jellyfin's build); update both together.
    implementation("androidx.media3:media3-exoplayer:1.9.0")
    // HLS radio streams (issue #353), the same Media3 version as the rest.
    implementation("androidx.media3:media3-exoplayer-hls:1.9.0")
    implementation("androidx.media3:media3-session:1.9.0")
    implementation("androidx.media3:media3-datasource-okhttp:1.9.0")
    implementation("androidx.media3:media3-database:1.9.0")
    // Google Cast: plays the queue on a Chromecast or Google TV (needs Google Play services on the phone).
    implementation("androidx.media3:media3-cast:1.9.0")
    implementation("androidx.mediarouter:mediarouter:1.7.0")
    // FFmpeg audio decoders (ALAC, and FLAC/MP3/AAC/AC-3 as backups) for formats the phone can't play itself.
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

    // Fast tests of the app's own logic, run on the build machine on every push (app/src/test).
    testImplementation("junit:junit:4.13.2")

    // Screenshot tests (issue #710): parts of the app drawn on Robolectric and compared with the approved images in
    // app/src/test/screenshots. Roborazzi takes Compose from the app, so nothing here moves Compose's version.
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.84.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.84.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-junit-rule:1.84.0")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")

    // Tests that run on an Android emulator in CI (see .github/workflows/ci.yml).
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:rules:1.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// CHANGELOG.md (updated by CI before the build) goes into the APK's assets, for Settings → What's new.
abstract class BundleChangelog : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val changelog: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val dir = outputDir.get().asFile
        dir.deleteRecursively()
        dir.mkdirs()
        changelog.get().asFile.copyTo(File(dir, "CHANGELOG.md"), overwrite = true)
    }
}

val bundleChangelog = tasks.register<BundleChangelog>("bundleChangelog") {
    changelog.set(rootProject.layout.projectDirectory.file("CHANGELOG.md"))
}

// The words the app's own code writes to its log (log/LogCleaner.kt).
val logWords = tasks.register<app.siansa.words.LogWords>("logWords") {
    sources.from(layout.projectDirectory.dir("src/main/java"))
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(logWords, app.siansa.words.LogWords::getOutputDir)
        variant.sources.assets?.addGeneratedSourceDirectory(bundleChangelog, BundleChangelog::outputDir)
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

// Screenshot tests (issue #710): the approved images live next to the tests, so a pull request shows them changing.
roborazzi {
    outputDir.set(file("src/test/screenshots"))
}

// With -Pcoverage: count what the tests on Robolectric reach too. It loads the app's classes itself, without the place
// JaCoCo tells an app's class by, so all of them were left out and the share came out at half of what it is. Set once
// the plan is ready: the test task has JaCoCo's settings only by then.
if (providers.gradleProperty("coverage").isPresent) {
    gradle.taskGraph.whenReady {
        allTasks.filterIsInstance<Test>().forEach { test ->
            test.maxHeapSize = "2g"  // it keeps count of far more classes this way
            test.extensions.findByType<JacocoTaskExtension>()?.apply {
                isIncludeNoLocationClasses = true
                excludes = listOf("jdk.internal.*")  // Java's own, which JaCoCo can't read this way
            }
        }
    }
}
