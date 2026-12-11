plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "app.nastolki.prototype"
    compileSdk = 35
    defaultConfig {
        applicationId = "app.nastolki.prototype"
        minSdk = 26
        targetSdk = 35
        versionCode = providers.gradleProperty("previewVersionCode").map(String::toInt).orNull
            ?: System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionName = providers.gradleProperty("previewVersionName").getOrElse("0.1-prototype")
    }
    flavorDimensions += "renderer"
    productFlavors {
        create("composeDemo") {
            dimension = "renderer"
            applicationIdSuffix = ".compose"
            manifestPlaceholders["prototypeName"] = "Настолки · Preview"
        }
    }
    buildTypes {
        create("preview") {
            initWith(getByName("release"))
            applicationIdSuffix = ".preview"
            versionNameSuffix = "-preview"
        }
    }
    buildFeatures { compose = true }
    testOptions { unitTests.isIncludeAndroidResources = true }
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
    add("composeDemoImplementation", "androidx.room:room-runtime:2.7.2")
    add("composeDemoImplementation", "androidx.camera:camera-camera2:1.4.2")
    add("composeDemoImplementation", "androidx.camera:camera-lifecycle:1.4.2")
    add("composeDemoImplementation", "androidx.camera:camera-view:1.4.2")
    // Bundled model: barcode reading works on the first launch without downloading a Play Services model.
    add("composeDemoImplementation", "com.google.mlkit:barcode-scanning:17.3.0")
    add("composeDemoImplementation", "androidx.work:work-runtime:2.10.0")
    add("kspComposeDemo", "androidx.room:room-compiler:2.7.2")
    add("composeDemoImplementation", platform("androidx.compose:compose-bom:2025.05.01"))
    add("composeDemoImplementation", "androidx.activity:activity-compose:1.10.1")
    add("composeDemoImplementation", "androidx.compose.foundation:foundation")
    add("composeDemoImplementation", "androidx.compose.material3:material3")
    testImplementation("junit:junit:4.13.2")
    add("testComposeDemoImplementation", "org.json:json:20240303")
    add("testComposeDemoImplementation", "androidx.compose.ui:ui-test-junit4")
    add("testComposeDemoImplementation", "androidx.test.ext:junit:1.2.1")
    add("testComposeDemoImplementation", "org.robolectric:robolectric:4.16.1")
}
