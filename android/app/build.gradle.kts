import com.google.firebase.crashlytics.buildtools.gradle.CrashlyticsExtension
import java.security.MessageDigest
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

val hasGoogleServices = file("google-services.json").let { it.exists() && it.length() > 0 }
val requireReleaseConfig = (
    findProperty("requireReleaseConfig")?.toString()?.equals("true", ignoreCase = true) == true
) || System.getenv("REQUIRE_RELEASE_CONFIG").equals("true", ignoreCase = true)

if (hasGoogleServices) {
    apply(plugin = "com.google.gms.google-services")
    apply(plugin = "com.google.firebase.crashlytics")
    apply(plugin = "com.google.firebase.firebase-perf")
} else if (requireReleaseConfig) {
    throw GradleException(
        "Missing android/app/google-services.json. Configure the FIREBASE_GOOGLE_SERVICES_JSON secret so FirebaseAuth/Firestore/Crashlytics initialize in release APKs."
    )
} else {
    logger.lifecycle("google-services.json not found; skipping Google Services, Crashlytics, and Performance plugins.")
}

val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}

android {
    namespace = "com.dawainnovation.lens"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.dawainnovation.lens"
        minSdk = 24
        targetSdk = 36
        // Strictly higher than Capacitor's versionCode=35 / versionName="1.9.0"
        // so Android PackageInstaller upgrades existing Capacitor installs seamlessly in-place.
        versionCode = 45
        versionName = "2.0.11"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true

        buildConfigField("String", "API_BASE_URL", "\"https://dawa-lens.onrender.com/api/v1\"")
        buildConfigField(
            "String",
            "GOOGLE_WEB_CLIENT_ID",
            "\"78961271210-2gpab7dn81etserqhja299sqvqcrbe42.apps.googleusercontent.com\""
        )
        buildConfigField("String", "GITHUB_RELEASES_URL", "\"https://api.github.com/repos/EmmahOwens/dawa-lens/releases/latest\"")
    }

    signingConfigs {
        val ksPath = keystoreProps.getProperty("storeFile") ?: System.getenv("DAWA_KEYSTORE_FILE")
        val ksStorePassword = keystoreProps.getProperty("storePassword") ?: System.getenv("DAWA_KEYSTORE_PASSWORD")
        val ksKeyAlias = keystoreProps.getProperty("keyAlias") ?: System.getenv("DAWA_KEY_ALIAS")
        val ksKeyPassword = keystoreProps.getProperty("keyPassword") ?: System.getenv("DAWA_KEY_PASSWORD")
        if (!ksPath.isNullOrBlank()) {
            val ksFile = File(ksPath).let { if (it.isAbsolute) it else rootProject.file(ksPath) }
            if (ksFile.exists() && !ksStorePassword.isNullOrBlank() && !ksKeyAlias.isNullOrBlank() && !ksKeyPassword.isNullOrBlank()) {
                create("releaseCustom") {
                    storeFile = ksFile
                    storePassword = ksStorePassword
                    keyAlias = ksKeyAlias
                    keyPassword = ksKeyPassword
                }
            }
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86_64")
            isUniversalApk = false
        }
    }

    @Suppress("DEPRECATION")
    applicationVariants.all {
        val variantName = versionName
        outputs.all {
            val outputImpl = this as? com.android.build.gradle.internal.api.BaseVariantOutputImpl
            val abi = outputImpl?.getFilter(com.android.build.OutputFile.ABI)
            if (outputImpl != null) {
                outputImpl.outputFileName = if (abi != null) {
                    "dawa-lens-$variantName-$abi.apk"
                } else {
                    "dawa-lens-$variantName.apk"
                }
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            applicationIdSuffix = ""
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            val customReleaseSigning = signingConfigs.findByName("releaseCustom")
            if (customReleaseSigning != null) {
                signingConfig = customReleaseSigning
            } else if (requireReleaseConfig) {
                throw GradleException(
                    "Missing release signing keystore. Configure DAWA_KEYSTORE_BASE64 / DAWA_KEYSTORE_PASSWORD / DAWA_KEY_ALIAS / DAWA_KEY_PASSWORD secrets (or android/keystore.properties) so OTA updates keep a stable signing certificate."
                )
            } else {
                logger.warn("releaseCustom signing config not found; falling back to debug keystore for local build.")
                // Matches Capacitor's `signingConfigs.debug` (`~/.android/debug.keystore`) by default
                // unless `keystore.properties` or `DAWA_KEYSTORE_*` env vars are provided.
                signingConfig = signingConfigs.getByName("debug")
            }
            if (hasGoogleServices) {
                val disableCrashlyticsUpload = System.getenv("DISABLE_CRASHLYTICS_UPLOAD").equals("true", ignoreCase = true)
                configure<CrashlyticsExtension> {
                    mappingFileUploadEnabled = !disableCrashlyticsUpload
                    nativeSymbolUploadEnabled = !disableCrashlyticsUpload
                    unstrippedNativeLibsDir = file("src/main/jniLibs")
                }
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = false
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    androidResources {
        localeFilters += listOf("en")
    }

    packaging {
        jniLibs {
            // DEFLATE-compresses native .so libraries inside standalone GitHub Release APKs,
            // shrinking each ABI APK download by ~16 MB while keeping minSdk 24 compatibility.
            useLegacyPackaging = true
        }
        resources {
            excludes += listOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/DEPENDENCIES",
                "/META-INF/LICENSE*",
                "/META-INF/NOTICE*",
                "/META-INF/*.version",
                "/DebugProbesKt.bin",
                "/kotlin-tooling-metadata.json",
                "/*.proto",
                "/google/protobuf/*.proto",
                "/google/api/*.proto",
                "/google/logging/**/*.proto",
                "/google/type/*.proto",
                "/google/rpc/*.proto",
                "/google/firestore/**/*.proto",
                "/firebase-*.properties",
                "/play-services-*.properties",
                "/vision-*.properties",
                "/core-common.properties",
                "/image.properties",
                "/recaptcha.properties",
                "/integrity.properties",
                "/common.properties",
                "/googleid.properties",
                "/protolite-well-known-types.properties",
            )
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    constraints {
        implementation("org.jetbrains.kotlin:kotlin-stdlib-jdk7:2.1.0")
        implementation("org.jetbrains.kotlin:kotlin-stdlib-jdk8:2.1.0")
    }

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.startup.runtime)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.security.crypto)

    // Jetpack Compose
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.animation)
    implementation(libs.compose.foundation)
    implementation(libs.haze)
    implementation(libs.androidx.glance)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    // Hilt DI
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.hilt.work)
    ksp(libs.hilt.androidx.compiler)

    // Room + SQLCipher
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.sqlcipher.android)
    implementation(libs.sqlite.ktx)

    // WorkManager & Coroutines & Serialization
    implementation(libs.work.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.kotlinx.serialization.json)

    // Network & SSE
    implementation(libs.okhttp)
    implementation(libs.okhttp.sse)
    implementation(libs.okhttp.logging)
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)

    // Firebase BoM & Credential Manager
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.messaging)
    implementation(libs.firebase.crashlytics)
    implementation(libs.firebase.crashlytics.ndk)
    implementation(libs.firebase.perf)
    implementation(libs.credentials)
    implementation(libs.credentials.play.services)
    implementation(libs.googleid)

    // Location, CameraX & ML Kit
    implementation(libs.play.services.location)
    implementation(libs.mlkit.text.recognition)
    implementation(libs.mlkit.barcode.scanning)
    implementation(libs.onnxruntime.android)
    implementation(libs.camerax.core)
    implementation(libs.camerax.camera2)
    implementation(libs.camerax.lifecycle)
    implementation(libs.camerax.view)
    implementation("androidx.concurrent:concurrent-futures-ktx:1.2.0")
    implementation("com.google.guava:guava:32.1.3-android")

    // MapLibre & Lottie
    implementation(libs.maplibre.android)
    implementation(libs.lottie.compose)

    // Testing
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
}

tasks.register("generateReleaseChecksums") {
    description = "Generates SHA256SUMS.txt and per-APK .sha256 files for GitHub Releases updater verification."
    val expectedPrefix = "dawa-lens-${android.defaultConfig.versionName}"
    val releaseDirProvider = layout.buildDirectory.dir("outputs/apk/release")
    val debugDirProvider = layout.buildDirectory.dir("outputs/apk/debug")
    doLast {
        val releaseDir = releaseDirProvider.get().asFile
        val debugDir = debugDirProvider.get().asFile
        listOf(releaseDir, debugDir).filter { it.exists() }.forEach { dir ->
            dir.listFiles { f ->
                f.isFile &&
                    f.name.startsWith("dawa-lens-") &&
                    (f.name.endsWith(".apk", ignoreCase = true) || f.name.endsWith(".apk.sha256", ignoreCase = true)) &&
                    !f.name.startsWith(expectedPrefix)
            }?.forEach { stale -> stale.delete() }
        }
        if (!releaseDir.exists()) return@doLast
        val apks = releaseDir.listFiles { f -> f.isFile && f.name.endsWith(".apk", ignoreCase = true) }
            ?.sortedBy { it.name }
            .orEmpty()
        if (apks.isEmpty()) return@doLast

        val lines = mutableListOf<String>()
        for (apk in apks) {
            val digest = MessageDigest.getInstance("SHA-256")
            apk.inputStream().use { input ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buf)
                    if (read == -1) break
                    digest.update(buf, 0, read)
                }
            }
            val hex = digest.digest().joinToString("") { "%02x".format(it) }
            lines += "$hex  ${apk.name}"
            File(releaseDir, "${apk.name}.sha256").writeText("$hex  ${apk.name}\n")
        }
        val combined = lines.joinToString("\n") + "\n"
        File(releaseDir, "SHA256SUMS.txt").writeText(combined)
        File(releaseDir, "checksums.txt").writeText(combined)
    }
}

tasks.matching { it.name == "assembleRelease" }.configureEach {
    finalizedBy("generateReleaseChecksums")
}
