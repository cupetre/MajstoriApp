import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "mk.rapportino.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "mk.rapportino.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"

        // Empty URL = sample-data mode (no server).
        buildConfigField("String", "API_URL", "\"\"")
        buildConfigField("String", "API_TOKEN", "\"\"")
        manifestPlaceholders["cleartext"] = "false"
    }

    buildTypes {
        debug {
            // 10.0.2.2 is this PC as seen from the emulator. For a real phone on the same Wi-Fi, set
            // rapportino.apiUrl=http://<PC's LAN IP>:5080 in android/local.properties or gradle.properties.
            val apiUrl = localProperty("rapportino.apiUrl") ?: "http://10.0.2.2:5080"
            val token = localProperty("rapportino.apiToken") ?: "dev-goran-token"
            buildConfigField("String", "API_URL", "\"$apiUrl\"")
            buildConfigField("String", "API_TOKEN", "\"$token\"")
            manifestPlaceholders["cleartext"] = "true" // the dev server has no HTTPS
        }
        release {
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

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.work.runtime)

    testImplementation(libs.junit)
    testImplementation(libs.org.json) // Android's org.json is a stub in local unit tests
}

fun localProperty(name: String): String? {
    val file = rootProject.file("local.properties")
    val fromFile = if (file.exists()) Properties().apply { file.inputStream().use { load(it) } }.getProperty(name) else null
    return fromFile ?: providers.gradleProperty(name).orNull
}
