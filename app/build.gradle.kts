import java.util.Properties
import org.gradle.api.tasks.testing.logging.TestExceptionFormat

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Without this file the debug app uses the Firebase emulators, so nobody needs a project to build it.
if (file("google-services.json").exists()) {
    apply(plugin = libs.plugins.google.services.get().pluginId)
}

// The key for Google Maps is added per person, like google-services.json. Without one the app builds, and only the map
// of where people joined says that it won't load.
val mapsKey: String = Properties()
    .apply { rootProject.file("local.properties").takeIf(File::exists)?.inputStream()?.use(::load) }
    .getProperty("MAPS_API_KEY")
    .orEmpty()

android {
    namespace = "io.github.itsayyy.eventlottery"
    compileSdk {
        version = release(36)
    }

    defaultConfig {
        applicationId = "io.github.itsayyy.eventlottery"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "2.0"
        manifestPlaceholders["mapsKey"] = mapsKey
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        // Lets the tests on this computer load the app's text, fonts and colours.
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            // Gradle reuses old results when nothing changed. These two change what the tests find as well.
            it.inputs.file("../firebase/firestore.rules")
            it.inputs.property("emulators", System.getenv("FIRESTORE_EMULATOR_HOST").orEmpty())
            it.testLogging.exceptionFormat = TestExceptionFormat.FULL
        }
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.compose)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.work.runtime)
    implementation(libs.google.id)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.maps.compose)
    implementation(libs.zxing.core)

    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
}
