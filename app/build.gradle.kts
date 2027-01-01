plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.roborazzi)
}

android {
  namespace = "com.flux.hourglass"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.flux.hourglass"
    minSdk = 24
    targetSdk = 36
    val resolvedVersionName = (findProperty("VERSION_NAME") as String?) ?: "2.0.1"
    // Derived from versionName so it never needs a manual bump; keep this
    // formula in sync with scripts/export-play-store-release.ps1. Parsing
    // is lazy (inside the ?: branch) so an explicit VERSION_CODE override
    // still works even when versionName isn't in strict X.Y.Z form.
    versionCode = (findProperty("VERSION_CODE") as String?)?.toIntOrNull()
      ?: run {
        val parts = resolvedVersionName.split(".")
        require(parts.size == 3) {
          "VERSION_NAME '$resolvedVersionName' must be in X.Y.Z numeric form to derive a versionCode"
        }
        val (majorStr, minorStr, patchStr) = parts
        // ASCII digits only (Char.isDigit() is Unicode-aware and would
        // accept e.g. Arabic-Indic digits that toLong() can't parse).
        // Minor/patch capped to 3 digits (0-999) to match the formula's
        // own encoding radix (*1_000 / *1) — a 4-digit minor or patch
        // would spill into the next band and collide with, or exceed,
        // an adjacent version's derived code. Major gets one more digit
        // of slack; the Play Console ceiling check below catches
        // anything still too large, on either segment.
        fun isAsciiDigits(s: String, maxLen: Int) =
          s.isNotEmpty() && s.length <= maxLen && s.all { it in '0'..'9' }
        require(isAsciiDigits(majorStr, 4) && isAsciiDigits(minorStr, 3) && isAsciiDigits(patchStr, 3)) {
          "VERSION_NAME '$resolvedVersionName' must be in X.Y.Z numeric form (Y and Z each 0-999) to derive a versionCode"
        }
        // Long arithmetic so an oversized segment (e.g. a typo'd major)
        // can't silently wrap Int32 into a smaller-but-valid versionCode;
        // Play Console's own documented ceiling is 2_100_000_000.
        val derived = majorStr.toLong() * 1_000_000 + minorStr.toLong() * 1_000 + patchStr.toLong()
        require(derived in 1..2_100_000_000L) {
          "Derived versionCode $derived for VERSION_NAME '$resolvedVersionName' is outside Play Console's valid range (1..2,100,000,000)"
        }
        derived.toInt()
      }
    versionName = resolvedVersionName

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH")
        ?: System.getenv("RELEASE_STORE_FILE")
        ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD") ?: System.getenv("RELEASE_STORE_PASSWORD")
      keyAlias = System.getenv("KEY_ALIAS") ?: System.getenv("RELEASE_KEY_ALIAS") ?: "upload"
      keyPassword = System.getenv("KEY_PASSWORD") ?: System.getenv("RELEASE_KEY_PASSWORD")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // 시험판은 배포판 옆에 따로 깔린다.
      applicationIdSuffix = ".debug"
      val debugKeystore = file("${rootDir}/debug.keystore")
      if (debugKeystore.exists()) {
        signingConfig = signingConfigs.getByName("debugConfig")
      }
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  lint {
    checkReleaseBuilds = false
    abortOnError = false
  }
}

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.foundation)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.ktx)
  implementation(libs.kotlinx.coroutines.android)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  testImplementation(libs.roborazzi)
  testImplementation(libs.roborazzi.compose)
  testImplementation(libs.roborazzi.junit.rule)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
}
