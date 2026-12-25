import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// The part of KG Taxi that Android and iPhone share: texts, prices, places, rules.
plugins {
  alias(libs.plugins.kotlin.multiplatform)
  alias(libs.plugins.android.kotlin.multiplatform.library)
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
    }
  }
}
