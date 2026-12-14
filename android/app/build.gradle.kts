plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

// Test-channel signing for the `preview` build type. CI passes these from GitHub secrets
// (see .github/workflows/android-release.yml); nothing secret is ever stored in the repo.
val previewKeystore = providers.environmentVariable("ANDROID_KEYSTORE_FILE")
val previewKeystorePassword = providers.environmentVariable("ANDROID_KEYSTORE_PASSWORD")
val previewKeyAlias = providers.environmentVariable("ANDROID_KEY_ALIAS")
val previewKeyPassword = providers.environmentVariable("ANDROID_KEY_PASSWORD")
val previewSigningReady = previewKeystore.isPresent && previewKeystorePassword.isPresent &&
    previewKeyAlias.isPresent && previewKeyPassword.isPresent

// Robolectric 4.16.1: API 34 for UI tests, 35 for targetSdk, 36 for compile-time resources.
val ciRobolectric = providers.environmentVariable("GITHUB_ACTIONS").orNull == "true"
val robolectricSdkDir = layout.buildDirectory.dir("robolectric-sdks")
val prepareRobolectricSdks = if (ciRobolectric) {
    val versions = listOf("14-robolectric-10818077-i7", "15-robolectric-13954326-i7", "16-robolectric-13921718-i7")
    // Resolve each version separately; one configuration would select only the newest version.
    val jars = versions.map { version ->
        configurations.detachedConfiguration(dependencies.create("org.robolectric:android-all-instrumented:$version@jar"))
    }
    tasks.register<Sync>("prepareRobolectricSdks") {
        from(jars)
        into(robolectricSdkDir)
    }
} else null

android {
    namespace = "app.nastolki.prototype"
    compileSdk = 35
    defaultConfig {
        // Test channel id; Obtainium updates by it, do not change.
        applicationId = "app.nastolki.prototype.compose"
        minSdk = 26
        targetSdk = 35
        versionCode = providers.gradleProperty("previewVersionCode").map(String::toInt).orNull
            ?: System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionName = providers.gradleProperty("previewVersionName").getOrElse("0.1-prototype")
        manifestPlaceholders["appName"] = "Настолки · Preview"
        // Phones are arm64; x86_64 only for the CI emulator. Keeps Filament's native code out of 32-bit builds.
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }
    signingConfigs {
        if (previewSigningReady) create("preview") {
            storeFile = file(previewKeystore.get())
            storeType = "PKCS12"
            storePassword = previewKeystorePassword.get()
            keyAlias = previewKeyAlias.get()
            keyPassword = previewKeyPassword.get()
        }
    }
    buildTypes {
        create("preview") {
            initWith(getByName("release"))
            if (previewSigningReady) signingConfig = signingConfigs.getByName("preview")
            applicationIdSuffix = ".preview"
            versionNameSuffix = "-preview"
        }
    }
    buildFeatures { compose = true }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        // Reference screens for "PWA | APK" comparisons: only when CI passes -Pnastolki.shots=<dir>.
        unitTests.all { test ->
            if (prepareRobolectricSdks != null) {
                test.dependsOn(prepareRobolectricSdks)
                test.inputs.dir(robolectricSdkDir)
                test.systemProperty("robolectric.dependency.dir", robolectricSdkDir.get().asFile.absolutePath)
            } else {
                test.systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
            }
            val shots = providers.gradleProperty("nastolki.shots").orNull
            if (shots != null) {
                test.systemProperty("nastolki.shots", shots)
                test.systemProperty("roborazzi.test.record", "true")
                test.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // Compress native libraries for the prototype delivered as a downloaded APK.
    packaging { jniLibs.useLegacyPackaging = true }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

ksp { arg("room.schemaLocation", layout.projectDirectory.dir("schemas").asFile.absolutePath) }

dependencies {
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.room:room-runtime:2.7.2")
    implementation("androidx.camera:camera-camera2:1.4.2")
    implementation("androidx.camera:camera-lifecycle:1.4.2")
    implementation("androidx.camera:camera-view:1.4.2")
    // Bundled model: barcode reading works on the first launch without downloading a Play Services model.
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    implementation("androidx.work:work-runtime:2.10.0")
    // 3D scenes (camera move to the toolbox, box from the shelf): Filament + glTF loader, Apache-2.0.
    implementation("com.google.android.filament:filament-android:1.75.1")
    implementation("com.google.android.filament:gltfio-android:1.75.1")
    ksp("androidx.room:room-compiler:2.7.2")
    implementation(platform("androidx.compose:compose-bom:2025.05.01"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation("org.robolectric:robolectric:4.16.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.81.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.81.0")
}

// A preview APK without the test-channel key cannot update the app on phones: stop with a clear reason.
gradle.taskGraph.whenReady {
    val wantsPreview = allTasks.any { it.project == project && it.name.endsWith("Preview") &&
        (it.name.startsWith("assemble") || it.name.startsWith("package")) }
    if (wantsPreview && !previewSigningReady) throw GradleException(
        "Preview APK needs the test-channel key: set ANDROID_KEYSTORE_FILE, ANDROID_KEYSTORE_PASSWORD, " +
            "ANDROID_KEY_ALIAS and ANDROID_KEY_PASSWORD (in CI they come from GitHub secrets)."
    )
}
