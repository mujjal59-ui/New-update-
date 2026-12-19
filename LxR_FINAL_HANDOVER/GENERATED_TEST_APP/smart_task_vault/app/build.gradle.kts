import java.io.InputStream
import java.util.Properties

plugins {
  id("com.android.application")
  id("org.jetbrains.kotlin.plugin.compose")
}

android {
  namespace = "com.lxr.testapp.taskvault"
  compileSdk = 36

  val keystorePropsFile = rootProject.file("keystore.properties")
  val releaseProps = Properties()
  if (keystorePropsFile.exists()) { keystorePropsFile.inputStream().use<InputStream, Unit> { stream -> releaseProps.load(stream) } }

  defaultConfig {
    applicationId = "com.lxr.testapp.taskvault"
    minSdk = 26
    targetSdk = 36
    versionCode = 1
    versionName = "1.0.0"
  }

  signingConfigs {
    val hasReleaseKeystore = keystorePropsFile.exists() &&
      !releaseProps.getProperty("storeFile").isNullOrBlank() &&
      !releaseProps.getProperty("storePassword").isNullOrBlank() &&
      !releaseProps.getProperty("keyAlias").isNullOrBlank() &&
      !releaseProps.getProperty("keyPassword").isNullOrBlank()
    if (hasReleaseKeystore) {
      create("release") {
        storeFile = rootProject.file(releaseProps.getProperty("storeFile"))
        storePassword = releaseProps.getProperty("storePassword")
        keyAlias = releaseProps.getProperty("keyAlias")
        keyPassword = releaseProps.getProperty("keyPassword")
      }
    }
  }

  buildTypes {
    debug {
      // Debug builds use standard Android debug signing only.
    }
    release {
      isMinifyEnabled = false
      isShrinkResources = false
      val releaseSigning = signingConfigs.findByName("release")
      if (releaseSigning != null) {
        signingConfig = releaseSigning
      }
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
  }
}

gradle.taskGraph.whenReady {
  val wantsRelease = allTasks.any { it.name.contains("Release", ignoreCase = false) && (it.name.contains("assemble") || it.name.contains("bundle") || it.name.contains("package")) }
  if (wantsRelease && android.signingConfigs.findByName("release") == null) {
    throw GradleException("Release signing is not configured. Provide keystore.properties with storeFile, storePassword, keyAlias, and keyPassword. Release builds NEVER fall back to debug signing.")
  }
}

dependencies {
  implementation("androidx.core:core-ktx:1.18.0")
  implementation(platform("androidx.compose:compose-bom:2024.09.00"))
  implementation("androidx.activity:activity-compose:1.10.1")
  implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
  implementation("androidx.navigation:navigation-compose:2.8.9")
  implementation("androidx.compose.ui:ui")
  implementation("androidx.compose.material3:material3")
  implementation("androidx.compose.material:material-icons-extended")
}