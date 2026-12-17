plugins {
  id("com.android.application")
  id("org.jetbrains.kotlin.android")
  id("org.jetbrains.kotlin.plugin.compose")
}
android {
  namespace = "org.ecopiensa.ecooffice"
  compileSdk = 35
  defaultConfig {
    applicationId = "org.ecopiensa.ecooffice"
    minSdk = 26
    targetSdk = 35
    versionCode = 39
    versionName = "0.39.0-alpha"
    ndk { abiFilters += listOf("arm64-v8a","armeabi-v7a","x86_64") }
  }
  buildTypes {
    release { isMinifyEnabled = false }
    create("playRelease") {
      initWith(getByName("release"))
      matchingFallbacks += listOf("release")
      isMinifyEnabled = false
    }
  }
  compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
  kotlinOptions { jvmTarget = "17" }
  buildFeatures { compose = true }
}
dependencies {
 implementation("cz.adaptech.tesseract4android:tesseract4android:4.9.0")
 testImplementation("junit:junit:4.13.2")
 implementation("com.tom-roush:pdfbox-android:2.0.27.0")
 implementation(platform("androidx.compose:compose-bom:2024.12.01"))
 implementation("androidx.activity:activity-compose:1.9.3")
 implementation("androidx.compose.ui:ui")
 implementation("androidx.compose.ui:ui-tooling-preview")
 implementation("androidx.compose.foundation:foundation")
 implementation("androidx.compose.material3:material3")
 implementation("androidx.compose.material:material-icons-extended")
 implementation("androidx.documentfile:documentfile:1.0.1")
 debugImplementation("androidx.compose.ui:ui-tooling")
}
