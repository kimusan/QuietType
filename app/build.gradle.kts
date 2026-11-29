import java.util.Properties
import java.security.MessageDigest
import java.net.HttpURLConnection
import java.net.URI

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Pinned native ASR runtime. The AAR is NOT git-tracked (57 MB binary; the
// committed copy was removed in P4.1) — it is downloaded at build time from
// the pinned upstream release and SHA-256-verified, mirroring the project's
// own model-download policy. The checksum is also recorded in
// THIRD_PARTY_NOTICES.md; keep both in sync when bumping (P2.5).
val sherpaOnnxVersion = "1.13.3"
val sherpaAarUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/v$sherpaOnnxVersion/sherpa-onnx-$sherpaOnnxVersion.aar"
val sherpaAarSha256 = "243ad797a3b6e75ebbeaf7a2ab4aec0777e7d71b730685abb762a120940b07b6"
val sherpaAarFile = layout.projectDirectory.file("libs/sherpa-onnx-$sherpaOnnxVersion.aar").asFile

private fun File.sha256(): String = MessageDigest.getInstance("SHA-256")
    .digest(readBytes())
    .joinToString("") { byte -> String.format("%02x", byte) }

val downloadSherpaAar = tasks.register("downloadSherpaAar") {
    group = "build setup"
    description = "Downloads the pinned sherpa-onnx AAR (untracked) and verifies its SHA-256."
    inputs.property("sherpaAarUrl", sherpaAarUrl)
    inputs.property("sherpaAarSha256", sherpaAarSha256)
    outputs.file(sherpaAarFile)
    doLast {
        if (sherpaAarFile.exists() && sherpaAarFile.sha256().equals(sherpaAarSha256, ignoreCase = true)) {
            return@doLast
        }
        logger.lifecycle("Downloading $sherpaAarUrl ...")
        val tempFile = File(sherpaAarFile.parentFile, "${sherpaAarFile.name}.tmp")
        val connection = URI(sherpaAarUrl).toURL().openConnection() as HttpURLConnection
        connection.connectTimeout = 30_000
        connection.readTimeout = 300_000
        try {
            connection.inputStream.use { input ->
                tempFile.outputStream().use { output -> input.copyTo(output) }
            }
        } finally {
            connection.disconnect()
        }
        val actualSha256 = tempFile.sha256()
        if (!actualSha256.equals(sherpaAarSha256, ignoreCase = true)) {
            tempFile.delete()
            throw GradleException(
                "sherpa-onnx AAR checksum mismatch: expected $sherpaAarSha256, got $actualSha256. " +
                    "Refusing to use the downloaded file; not moved into place.",
            )
        }
        if (!tempFile.renameTo(sherpaAarFile)) {
            tempFile.delete()
            throw GradleException("Could not move the verified AAR into place at ${sherpaAarFile.absolutePath}.")
        }
    }
}

// The AAR dependency carries the download task as its build dependency, so
// every consumer (compile, lint, unit tests) orders it automatically.
val sherpaAarCollection = files(sherpaAarFile).builtBy(downloadSherpaAar)


// Pre-release builds pass a tag-derived version via Gradle properties so
// every APK has a unique, increasing versionCode (some OEM package
// installers silently refuse to reinstall the same version over an
// installed app) and a versionName matching the tag, visible in About.
val appVersionName = (project.findProperty("quiettypeVersionName") as? String).orEmpty().ifBlank { "0.1.0-dev" }
val appVersionCode = (project.findProperty("quiettypeVersionCode") as? String)?.toIntOrNull() ?: 1

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use(::load)
    }
}
val hasReleaseSigning = listOf(
    "storeFile",
    "storePassword",
    "keyAlias",
    "keyPassword",
).all { key -> keystoreProperties.getProperty(key).isNullOrBlank().not() }

android {
    namespace = "dk.schulz.quiettype"
    compileSdk = 37

    defaultConfig {
        applicationId = "dk.schulz.quiettype"
        minSdk = 26
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // The llama module builds arm64-v8a only and the sherpa runtime is
        // only ever exercised on arm64 devices; packaging the other ABIs the
        // AAR bundles (armeabi-v7a, x86, x86_64) only bloats the APK with
        // libraries that could never load successfully.
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // GitHub-hosted runners mint a fresh ~/.android/debug.keystore on
            // every run, so successive pre-release APKs have different
            // signatures and the device refuses to install them over each
            // other (forcing an uninstall that wipes downloaded models). When
            // a keystore.properties exists (CI restores it from a secret),
            // sign debug builds with that persistent key instead.
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.commons.compress)
    implementation(libs.kotlinx.coroutines.android)
    implementation(project(":llama-android"))
    implementation(sherpaAarCollection)

    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.junit)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}
