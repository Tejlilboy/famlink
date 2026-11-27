import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    // Kotlin itself is built into AGP 9; only the Compose compiler plugin is added.
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.google.services)
}

// Per-machine settings live in local.properties (git-ignored). See local.properties.example.
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun localProp(key: String, default: String) = localProps.getProperty(key, default).trim()

android {
    namespace = "com.famlink"
    // Android 17 (API 37), minor release 2. Current Compose needs at least 37.1.
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.famlink"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"

        buildConfigField("String", "NOTIFY_URL", "\"${localProp("famlink.notifyUrl", "")}\"")
    }

    buildTypes {
        debug {
            buildConfigField("boolean", "USE_EMULATOR", localProp("famlink.useEmulator", "false"))
            buildConfigField("String", "EMULATOR_HOST", "\"${localProp("famlink.emulatorHost", "10.0.2.2")}\"")
        }
        release {
            // Release builds always talk to the real Firebase project.
            buildConfigField("boolean", "USE_EMULATOR", "false")
            buildConfigField("String", "EMULATOR_HOST", "\"\"")
            isMinifyEnabled = false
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
}

ksp {
    arg("room.generateKotlin", "true")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.process)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.coroutines.android)
    implementation(libs.coroutines.play.services)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.messaging)

    // libsodium bindings. "@aar" = use the Android package that contains the native .so files.
    // JNA must also be the @aar flavour, otherwise the native bridge is missing at runtime.
    implementation("com.goterl:lazysodium-android:${libs.versions.lazysodium.get()}@aar")
    implementation("net.java.dev.jna:jna:${libs.versions.jna.get()}@aar")

    implementation(libs.camera.core)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.compose)
    implementation(libs.mlkit.barcode)
    implementation(libs.zxing.core)
    implementation(libs.androidx.exifinterface)
    implementation(libs.play.services.location)
}
