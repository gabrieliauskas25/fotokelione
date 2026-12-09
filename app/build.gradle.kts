import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Cloudflare Workers AI duomenys imami iš local.properties (šis failas NEĮKELIAMAS į GitHub):
//   CLOUDFLARE_ACCOUNT_ID=paskyros_id
//   CLOUDFLARE_API_TOKEN=raktas
val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

android {
    namespace = "lt.vilniustech.fotoredaktorius"
    compileSdk = 36

    defaultConfig {
        applicationId = "lt.vilniustech.fotoredaktorius"
        minSdk = 29          // Android 10+: nuotraukas į galeriją galima saugoti be papildomų leidimų
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        // BuildConfig.CLOUDFLARE_ACCOUNT_ID ir BuildConfig.CLOUDFLARE_API_TOKEN – pasiekiami kode
        buildConfigField("String", "CLOUDFLARE_ACCOUNT_ID", "\"${localProperties.getProperty("CLOUDFLARE_ACCOUNT_ID", "")}\"")
        buildConfigField("String", "CLOUDFLARE_API_TOKEN", "\"${localProperties.getProperty("CLOUDFLARE_API_TOKEN", "")}\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // CameraX – kamera valdoma iš MŪSŲ programėlės (ne kitos kameros programos)
    val camerax = "1.4.1"
    implementation("androidx.camera:camera-core:$camerax")
    implementation("androidx.camera:camera-camera2:$camerax")
    implementation("androidx.camera:camera-lifecycle:$camerax")
    implementation("androidx.camera:camera-view:$camerax")

    // OkHttp – HTTP užklausos į AI servisą (Cloudflare Workers AI)
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303") // tikras JSON unit testams (Android'o JSON testuose neveikia)
}
