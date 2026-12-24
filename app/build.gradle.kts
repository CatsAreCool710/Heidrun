plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Versions
//
// The version code is the number of commits in the history (git rev-list --count HEAD), so it
// rises with every commit and needs no hand-numbering. A stable release, a commit of its own on
// dev that main is brought up to, always has more commits than the dev builds before it, so stable
// can always update dev. It's the same on any machine with the full history, which reproducible-build
// verifiers have; -PversionCode=N overrides it where there's no history.
//
// The version name is baseVersionName for stable builds. Dev builds (-Pdev=true, as the dev
// workflow passes) add "-dev.<version code>", so a bug report names the exact build. Once
// baseVersionName is released (its tag v<version> exists), dev builds are named for the next
// patch instead, so a dev build made after 1.8.0 is 1.8.1-dev.N, not a 1.8.0 one.
val baseVersionName = "1.9.9"
val isDevBuild: Boolean = providers.gradleProperty("dev").map { it == "true" }.getOrElse(false)
val gitCommitCount: Int = runCatching {
    providers.exec { commandLine("git", "rev-list", "--count", "HEAD") }
        .standardOutput.asText.get().trim().toInt()
}.getOrDefault(0)
val appVersionCode: Int = providers.gradleProperty("versionCode").map { it.toInt() }
    .getOrElse(gitCommitCount)
    // Never below the last hand-numbered release, 37.
    .coerceAtLeast(38)
val isBaseReleased: Boolean = isDevBuild && runCatching {
    providers.exec { commandLine("git", "tag", "--list", "v$baseVersionName") }
        .standardOutput.asText.get().isNotBlank()
}.getOrDefault(false)
val devBaseVersionName: String = if (!isBaseReleased) baseVersionName else
    baseVersionName.split(".").let { parts ->
        (parts.dropLast(1) + (parts.last().toInt() + 1).toString()).joinToString(".")
    }
val appVersionName: String = if (isDevBuild) "$devBaseVersionName-dev.$appVersionCode" else baseVersionName

// The commit a build is made from, when it was committed, and whether tracked files had changes
// on top, for bug reports and the About screen. Each is the same for anyone building that commit,
// so reproducible builds still match; the time a build was made would not be, so it isn't kept.
fun gitOut(vararg args: String): String = runCatching {
    providers.exec { commandLine("git", *args) }.standardOutput.asText.get().trim()
}.getOrDefault("")
val gitCommit: String = gitOut("rev-parse", "--short=12", "HEAD").ifEmpty { "unknown" }
val gitCommitTime: Long = gitOut("log", "-1", "--format=%ct").toLongOrNull() ?: 0L
val gitDirty: Boolean = gitOut("status", "--porcelain", "--untracked-files=no").isNotEmpty()

// Test coverage, only when asked, as it slows the tests:
//   ./gradlew -Pcoverage=true :app:createDebugUnitTestCoverageReport
// The report is in app/build/reports/coverage/test/debug.
val coverage: Boolean = providers.gradleProperty("coverage").map { it == "true" }.getOrElse(false)

/** Prints the version name, for the release workflows to name tags and files. */
tasks.register("printVersionName") {
    val name = appVersionName
    doLast { println(name) }
}
android {
    namespace = "fail.terrible.dev.heidrun"
    compileSdk = 37
    defaultConfig {
        applicationId = "fail.terrible.dev.heidrun"
        minSdk = 26
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersionName
        buildConfigField("String", "GIT_COMMIT", "\"$gitCommit\"")
        buildConfigField("long", "GIT_COMMIT_TIME", "${gitCommitTime}L")
        buildConfigField("boolean", "GIT_DIRTY", "$gitDirty")
        buildConfigField("boolean", "DEV_BUILD", "$isDevBuild")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    // Release signing
    //
    // Reproducible-build verifiers (rbtlog, IzzyOnDroid, anyone following the README)
    // build from a clean checkout with no signing environment. They must get an
    // UNSIGNED release APK: the verifier supplies the signature from the published
    // artifact itself (apksigcopier) and compares the payload.
    //
    // What must never happen is a fall back to the debug signing config.
    //
    // Behaviour:
    //   - all four env vars set and the keystore exists -> sign with it
    //   - none set                                      -> build unsigned, say so
    //   - some set                                      -> fail, don't guess
    //   - -PrequireSigning=true                         -> fail if nothing will sign
    //     (for automated or scripted builds, where nobody reads the log)
    val keystorePath = providers.environmentVariable("KEYSTORE_FILE").orNull?.takeIf { it.isNotBlank() }
    val keystorePassword = providers.environmentVariable("KEYSTORE_PASSWORD").orNull?.takeIf { it.isNotBlank() }
    val keystoreAlias = providers.environmentVariable("KEY_ALIAS").orNull?.takeIf { it.isNotBlank() }
    val keystoreKeyPassword = providers.environmentVariable("KEY_PASSWORD").orNull?.takeIf { it.isNotBlank() }
    val requireSigning = providers.gradleProperty("requireSigning").orNull?.toBoolean() ?: false
    val injectedSigning = providers
    .gradleProperty("android.injected.signing.store.file").orNull
    ?.isNotBlank() == true

    val signingVarsPresent = listOf(
        "KEYSTORE_FILE" to keystorePath,
        "KEYSTORE_PASSWORD" to keystorePassword,
        "KEY_ALIAS" to keystoreAlias,
        "KEY_PASSWORD" to keystoreKeyPassword,
    )
    val signingVarsMissing = signingVarsPresent.filter { it.second == null }.map { it.first }
    val signingRequested = signingVarsMissing.size < signingVarsPresent.size

    if (signingRequested && signingVarsMissing.isNotEmpty()) {
        // A partially configured environment is always a mistake
        throw GradleException(
            "Release signing is partially configured. Missing: ${signingVarsMissing.joinToString(", ")}. " +
            "Set all of KEYSTORE_FILE, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD, or none of them " +
            "to build unsigned."
        )
    }
    if (signingRequested && !file(keystorePath!!).exists()) {
        throw GradleException("KEYSTORE_FILE is set to '$keystorePath' but no such file exists.")
    }
    if (requireSigning && !signingRequested && !injectedSigning) {
        throw GradleException(
            "-PrequireSigning=true was passed but no signing environment is configured. " +
            "Set KEYSTORE_FILE, KEYSTORE_PASSWORD, KEY_ALIAS and KEY_PASSWORD, or build " +
            "through Android Studio's signing wizard."
        )
    }

    // Record the mode in the build log so a verifier's transcript says which one ran,
    // and so "why won't this install" answers itself.
    logger.lifecycle(
        when {
            signingRequested -> "Heidrun: release will be signed with the configured keystore."
            injectedSigning -> "Heidrun: release will be signed with the injected (IDE wizard) keystore."
            else -> "Heidrun: release will be UNSIGNED (no signing environment set). " +
                "Use apksigcopier to attach the published signature when verifying."
        }
    )

    signingConfigs {
        if (signingRequested) {
            create("release") {
                storeFile = file(keystorePath!!)
                storePassword = keystorePassword
                keyAlias = keystoreAlias
                keyPassword = keystoreKeyPassword
            }
        }
    }
    buildTypes {
        getByName("debug") {
            applicationIdSuffix = ".debug"
            enableUnitTestCoverage = coverage
        }
        // For testing screens on a phone: a debug build that installs beside the debug app,
        // with data of its own. Block its network before running it, so it can't reach a server:
        //   adb shell cmd connectivity set-package-networking-enabled false fail.terrible.dev.heidrun.uitest
        create("uitest") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".uitest"
            matchingFallbacks += "debug"
        }
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                          "proguard-rules.pro"
            )
            // Explicitly null when unsigned. Never the debug config - see the note above
            // the signingConfigs block.
            signingConfig = if (signingRequested) signingConfigs.getByName("release") else null
        }
        // Shrunk by R8 exactly as release is, but signed with the debug key and installed beside
        // the release app, with data of its own, to try a release build on a phone before
        // publishing: tests run the code before R8, so only this shows what R8 made of it.
        //   ./gradlew :app:assembleReleasetest -Pdev=true
        create("releasetest") {
            initWith(getByName("release"))
            applicationIdSuffix = ".releasetest"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }
    testOptions {
        // Robolectric reads the app's own strings and resources.
        unitTests.isIncludeAndroidResources = true
        // Robolectric loads the app's classes itself, without the location JaCoCo expects, so
        // they're counted only with this.
        unitTests.all { test ->
            // Spread over several processes, each with room for Robolectric: each test cleans up
            // after itself, so they don't share anything. -PtestForks=N overrides the count.
            test.maxParallelForks = (findProperty("testForks") as String?)?.toInt()
                ?: (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 8)
            test.maxHeapSize = "2g"
            // A TLS server in a test (VmTlsPinTest) runs inside Robolectric, whose InetAddress
            // reaches into java.net by reflection.
            test.jvmArgs("--add-opens", "java.base/java.net=ALL-UNNAMED")
            test.extensions.findByType(org.gradle.testing.jacoco.plugins.JacocoTaskExtension::class.java)?.apply {
                isIncludeNoLocationClasses = true
                excludes = listOf("jdk.internal.*")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        buildConfig = true
        compose = true
    }
    androidResources {
        // PNG is already deflate-compressed internally, so packing it again gains almost
        // nothing and costs a decompression on every read. Storing it lets the file be
        // mapped straight from the APK.
        noCompress += "png"
    }
    packaging {
        resources {
            excludes += "META-INF/version-control-info.textproto"
        }
    }
    dependenciesInfo {
        // Disables dependency metadata when building APKs (for IzzyOnDroid/F-Droid)
        includeInApk = false
        // Disables dependency metadata when building Android App Bundles (for Google Play)
        includeInBundle = false
    }
}
// Kotlin 2.3
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}
dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.collections.immutable)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.material)
    implementation("com.pierfrancescosoffritti.androidyoutubeplayer:core:13.0.0")
    // Media3 / ExoPlayer for inline Twitter/X video playback. HLS module is needed because
    // fxtwitter returns progressive MP4 for most clips but HLS (.m3u8) for longer ones; all
    // three modules must share the same version.
    implementation("androidx.media3:media3-exoplayer:1.10.0")
    implementation("androidx.media3:media3-exoplayer-hls:1.10.0")
    implementation("androidx.media3:media3-ui:1.10.0")
    implementation("com.squareup.okhttp3:okhttp:5.3.0")
    // BouncyCastle's lightweight API: Secure DCC's self-signed certificates, Argon2 for backup
    // passphrases, and reading imported login keys. We use the low-level org.bouncycastle.*
    // classes directly (no JCA provider registration), so it never collides with Android's
    // platform-repackaged com.android.org.bouncycastle.
    implementation("org.bouncycastle:bcprov-jdk18on:1.78.1")
    // Scripts' regexes: RE2/J matches in time linear in the text, so no pattern can hang the app
    // as a backtracking one can.
    implementation("com.google.re2j:re2j:1.9")
    // Off-the-Record messaging (OTR 2 and 3) for private conversations. Apache-2.0, pure Java
    // over the platform's JCA (DSA, DH, AES, SHA), with no dependencies of its own.
    implementation("org.jitsi:org.otr4j:0.23")
    // Password-protected zips of exported history: AES-256 entries written as a stream. Apache-2.0,
    // with no dependencies of its own.
    implementation("net.lingala.zip4j:zip4j:2.11.6")
    // UnifiedPush connector: Web Push transport for the draft/webpush IRC extension.
    implementation("org.unifiedpush.android:connector:3.0.10")
    testImplementation(libs.junit)
    // The real org.json for unit tests: Android's own is a stub there that throws, so code that
    // saves or reads JSON can be tested. Same API as the platform's.
    testImplementation("org.json:json:20250517")
    // Runs Android code on the JVM, so tests can drive the whole view model against a fake IRC
    // server. Tests only: none of it ships in the app.
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    // Compose screens under Robolectric, as the unit tests run.
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
