plugins {
  alias(libs.plugins.android.application)
}

android {
  namespace = "com.apkade.player"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.apkade.template.player"
    minSdk = 24
    targetSdk = 36
    versionCode = 1
    versionName = "__APKADE_VER_NAME__"
    ndk {
      abiFilters += listOf("arm64-v8a", "armeabi-v7a")
    }
  }

  buildTypes {
    release {
      isMinifyEnabled = false
      isCrunchPngs = false
    }
    debug {
      isMinifyEnabled = false
      isCrunchPngs = false
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }

  packaging {
    jniLibs {
      useLegacyPackaging = true
    }
  }

  dependenciesInfo {
    includeInApk = false
    includeInBundle = false
  }
}

dependencies {
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.libretrodroid)
}
