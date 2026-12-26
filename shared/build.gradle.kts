import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// The part of KG Taxi that Android and iPhone share: texts, prices, places, rules.
plugins {
  alias(libs.plugins.kotlin.multiplatform)
  alias(libs.plugins.android.kotlin.multiplatform.library)
  alias(libs.plugins.google.devtools.ksp)
}

kotlin {
  android {
    namespace = "com.kgtaxi.shared"
    compileSdk = 37
    minSdk = 24
    compilerOptions { jvmTarget.set(JvmTarget.JVM_11) }
  }
  iosArm64()
  iosSimulatorArm64()

  sourceSets {
    commonMain.dependencies {
      api(libs.compose.runtime.mp)
      implementation(libs.kotlinx.coroutines.core)
      implementation(libs.kotlinx.serialization.json)
      // The phone's own database and settings; both libraries work on iPhone too.
      api(libs.androidx.room.runtime)
      api(libs.androidx.datastore.preferences.core)
    }
    androidMain.dependencies {
      implementation(libs.okhttp)
    }
    iosMain.dependencies {
      implementation(libs.androidx.sqlite.bundled)
    }
  }
}

dependencies {
  add("kspAndroid", libs.androidx.room.compiler)
  add("kspIosArm64", libs.androidx.room.compiler)
  add("kspIosSimulatorArm64", libs.androidx.room.compiler)
}
