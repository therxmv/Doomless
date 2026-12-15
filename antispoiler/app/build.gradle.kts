import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
}

android {
  namespace = "com.therxmv.doomless"
  compileSdk = 36
  defaultConfig {
    applicationId = "com.therxmv.doomless"
    minSdk = 34
    targetSdk = 36
    versionCode = 10
    versionName = "1.0"
    ndk { abiFilters += "arm64-v8a" }
  }

  // One key for both build types, so a release can be installed over a debug build.
  val keyProps = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
  }
  if (keyProps.isNotEmpty()) {
    signingConfigs.create("app") {
      storeFile = rootProject.file(keyProps.getProperty("storeFile"))
      storePassword = keyProps.getProperty("password")
      keyAlias = keyProps.getProperty("alias")
      keyPassword = keyProps.getProperty("password")
    }
  }

  buildTypes {
    debug { signingConfigs.findByName("app")?.let { signingConfig = it } }
    release {
      signingConfigs.findByName("app")?.let { signingConfig = it }
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildFeatures {
    compose = true
    aidl = false
    buildConfig = false
    shaders = false
  }

  // Read straight from the APK; see SmartCheck.
  androidResources { noCompress += "onnx" }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }
}

kotlin {
  jvmToolchain(17)
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)

  // Core Android dependencies
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.activity.compose)

  // Arch Components
  implementation(libs.androidx.lifecycle.runtime.compose)

  // Compose
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  // Tooling
  debugImplementation(libs.androidx.compose.ui.tooling)

  // Local tests: jUnit, coroutines, Android runner
  testImplementation(libs.junit)

  implementation(libs.kotlinx.serialization.json)
  // Latin text recognition with the model bundled in the APK, so it works offline
  implementation(libs.mlkit.text.recognition)
  // Runs the smart check's model on the phone
  implementation(libs.onnxruntime.android)
}
