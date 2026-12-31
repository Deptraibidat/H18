import java.util.Properties
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

val keystorePropertiesFile = rootProject.file("../keys/keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}

fun hexToBytes(hex: String): ByteArray {
    val clean = hex.trim().lowercase().replace(":", "")
    require(clean.length % 2 == 0) { "Invalid hex length" }
    return ByteArray(clean.length / 2) { i ->
        clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
    }
}

fun bytesToHex(bytes: ByteArray): String =
    bytes.joinToString("") { "%02x".format(it) }

val appLockPropertiesFile = rootProject.file("../keys/applock.properties")
var appLockEnabled = false
var appLockHashHex = ""
var appLockSaltHex = ""
var appLockIters = 210000
var expectedCertHex = ""

if (appLockPropertiesFile.exists()) {
    val props = Properties().apply {
        appLockPropertiesFile.inputStream().use { load(it) }
    }
    val lockEnabledFlag = props.getProperty("enabled", "true").trim().lowercase() != "false"
    val pw = props.getProperty("passphrase", "")
    val salt = props.getProperty("saltHex", "").trim().lowercase()
    val iters = props.getProperty("iterations", "210000").trim().toIntOrNull() ?: 210000
    val cert = props.getProperty("expectedCertSha256", "").trim().lowercase().replace(":", "")
    // Always keep signing certificate anti-tamper active even when the password prompt is paused.
    expectedCertHex = cert
    if (lockEnabledFlag && pw.length >= 6 && salt.length >= 32) {
        val spec = PBEKeySpec(pw.toCharArray(), hexToBytes(salt), iters, 256)
        val skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val derived = skf.generateSecret(spec).encoded
        spec.clearPassword()
        appLockEnabled = true
        appLockHashHex = bytesToHex(derived)
        appLockSaltHex = salt
        appLockIters = iters
    }
}

// Write generated header instead of changing CMake cache args so lock toggles rebuild incrementally.
val securityHeaderDir = layout.buildDirectory.dir("generated/security").get().asFile
securityHeaderDir.mkdirs()
val securityHeaderFile = File(securityHeaderDir, "security_config.h")
val securityHeaderContent = """
#pragma once
#define APP_LOCK_ENABLED ${if (appLockEnabled) 1 else 0}
#define APP_LOCK_HASH_HEX "$appLockHashHex"
#define APP_LOCK_SALT_HEX "$appLockSaltHex"
#define APP_LOCK_ITERS $appLockIters
#define APP_EXPECTED_CERT_HEX "$expectedCertHex"
""".trimIndent() + "\n"
if (!securityHeaderFile.exists() || securityHeaderFile.readText() != securityHeaderContent) {
    securityHeaderFile.writeText(securityHeaderContent)
}

android {
    namespace = "com.personal.gamelauncher"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.personal.gamelauncher"
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = "1.0.1"

        buildConfigField("boolean", "APP_LOCK_ENABLED", appLockEnabled.toString())

        ndk {
            abiFilters += "arm64-v8a"
        }

        externalNativeBuild {
            cmake {
                cppFlags += listOf("-std=c++17", "-O2", "-fexceptions")
                arguments += listOf("-DANDROID_STL=c++_shared")
            }
        }
    }

    signingConfigs {
        create("personal") {
            if (keystorePropertiesFile.exists()) {
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            if (keystorePropertiesFile.exists()) {
                signingConfig = signingConfigs.getByName("personal")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (keystorePropertiesFile.exists()) {
                signingConfig = signingConfigs.getByName("personal")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    ndkVersion = "27.2.12479018"

    externalNativeBuild {
        cmake {
            version = "3.22.1"
            path = file("src/main/cpp/CMakeLists.txt")
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("androidx.documentfile:documentfile:1.0.1")

    testImplementation("junit:junit:4.13.2")
}
