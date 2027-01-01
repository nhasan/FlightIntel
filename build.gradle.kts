import java.util.Properties
import java.io.FileInputStream

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.google.services)
    alias(libs.plugins.kotlin.parcelize)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kotlin.compose)
}

allprojects {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencies {
    implementation (fileTree(mapOf("include" to "*.jar", "dir" to "libs")))
    implementation (libs.play.services.location)
    implementation (libs.firebase.messaging)
    implementation (libs.androidx.core.ktx)
    implementation (libs.androidx.core.splashscreen)
    implementation (libs.kotlinx.coroutines.core)
    implementation (libs.kotlinx.coroutines.android)
    implementation (libs.kotlinx.serialization.json)
    implementation (libs.gson)
    implementation (libs.osmdroid.android)
    implementation (platform(libs.androidx.compose.bom))
    implementation (libs.androidx.compose.material3)
    implementation (libs.androidx.compose.ui.tooling.preview)
    implementation (libs.androidx.activity.compose)
    implementation (libs.androidx.lifecycle.runtime.compose)
    implementation (libs.androidx.lifecycle.process)
    implementation (libs.androidx.lifecycle.viewmodel.compose)
    implementation (libs.androidx.lifecycle.viewmodel.navigation3)
    implementation (libs.androidx.navigation3.runtime)
    implementation (libs.androidx.navigation3.ui)
    debugImplementation (libs.androidx.compose.ui.tooling)
    testImplementation (libs.junit)

    constraints {
        implementation(libs.androidx.fragment) {
            because("Play services requests Fragment 1.1.0, which predates the Activity Result API used by Checklists")
        }
    }
}

// Missing where the release key isn't kept, such as on CI: release builds
// there are left unsigned
val keystorePropertiesFile: File = rootProject.file("keystore.properties")
val keystoreProperties = Properties()
if (keystorePropertiesFile.exists()) {
    keystoreProperties.load(FileInputStream(keystorePropertiesFile))
}

android {
    namespace = "com.nadmm.airports"

    defaultConfig {
        applicationId = "com.nadmm.airports"
        minSdk = 30
        targetSdk = 37
        compileSdk {
            version = release(37) {
                minorApiLevel = 2
            }
        }
        versionName = "26.12.07"
        versionCode = 261207
        buildToolsVersion = "37.0.0"
    }

    signingConfigs {
        if (keystorePropertiesFile.exists()) {
            create("release") {
                keyAlias = keystoreProperties["keyAlias"] as String
                keyPassword = keystoreProperties["keyPassword"] as String
                storeFile = file(keystoreProperties["storeFile"] as String)
                storePassword = keystoreProperties["storePassword"] as String
            }
        }
    }

    buildTypes {
        getByName("debug") {
        }
        getByName("release") {
            ndk {
                // Use "SYMBOL_TABLE" for smaller size (function names only)
                // or "FULL" for complete file names and line numbers
                debugSymbolLevel = "SYMBOL_TABLE"
            }
        }
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
        }
    }

    buildFeatures {
        compose = true
        resValues = true
    }

    compileOptions {
        // Sets Java compatibility to Java 25
        sourceCompatibility = JavaVersion.VERSION_25
        targetCompatibility = JavaVersion.VERSION_25
    }
}

kotlin {
    jvmToolchain(25)
}

// Display assertions use US number formatting regardless of the build machine's locale.
tasks.withType<Test>().configureEach {
    systemProperty("user.language.format", "en")
    systemProperty("user.country.format", "US")
}

// In AGP 9.0 applicationVariants is removed. A simpler way to rename outputs is to change the archivesName
base.archivesName.set("flightintel-${android.defaultConfig.versionName}")
