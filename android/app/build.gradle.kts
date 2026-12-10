plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

val phoneOnly = providers.gradleProperty("phoneOnly").map(String::toBoolean).orElse(false)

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
        create("godotDemo") {
            dimension = "renderer"
            applicationIdSuffix = ".godot"
            manifestPlaceholders["prototypeName"] = "Настолки · Godot"
            ndk { abiFilters += if (phoneOnly.get()) setOf("arm64-v8a") else setOf("arm64-v8a", "x86_64") }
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
    androidResources { noCompress += "pck" }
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
    add("godotDemoImplementation", "org.godotengine:godot:4.7.2.stable")
    add("godotDemoImplementation", "androidx.fragment:fragment:1.8.6")
    // The module-wide Compose compiler also runs for the host-only Godot flavor.
    add("godotDemoImplementation", "androidx.compose.runtime:runtime:1.8.2")
    testImplementation("junit:junit:4.13.2")
    add("testComposeDemoImplementation", "org.json:json:20240303")
    add("testComposeDemoImplementation", "androidx.compose.ui:ui-test-junit4")
    add("testComposeDemoImplementation", "androidx.test.ext:junit:1.2.1")
    add("testComposeDemoImplementation", "org.robolectric:robolectric:4.16.1")
}

val godotDir = rootProject.layout.projectDirectory.dir("godot")
val importGodot by tasks.registering(Exec::class) {
    inputs.files(fileTree(godotDir) { exclude(".godot/**") })
    outputs.dir(godotDir.dir(".godot/imported"))
    workingDir(godotDir)
    executable = providers.environmentVariable("GODOT").getOrElse("godot")
    args("--headless", "--editor", "--import")
}
abstract class PackGodot : Exec() {
    @get:OutputDirectory abstract val outputDir: DirectoryProperty
}

val packGodot by tasks.registering(PackGodot::class) {
    dependsOn(importGodot)
    inputs.files(fileTree(godotDir) { exclude(".godot/**") })
    outputDir.set(layout.buildDirectory.dir("generated/godotAssets"))
    workingDir(godotDir)
    executable = providers.environmentVariable("GODOT").getOrElse("godot")
    doFirst {
        val pack = outputDir.file("case.pck").get().asFile
        pack.parentFile.mkdirs()
        setArgs(listOf("--headless", "--export-pack", "Prototype", pack.absolutePath))
    }
}

androidComponents {
    onVariants(selector().withFlavor("renderer" to "godotDemo")) { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(packGodot, PackGodot::outputDir)
    }
}
