import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// The part of KG Taxi that Android and iPhone share: texts, prices, places, rules.
plugins {
  alias(libs.plugins.kotlin.multiplatform)
  alias(libs.plugins.android.kotlin.multiplatform.library)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.compose.multiplatform)
}

kotlin {
  android {
    namespace = "com.kgtaxi.shared"
    compileSdk = 37
    minSdk = 24
    compilerOptions { jvmTarget.set(JvmTarget.JVM_11) }
    // Fonts and pictures of the shared screens go into the app.
    androidResources { enable = true }
  }
  compilerOptions { freeCompilerArgs.add("-Xexpect-actual-classes") }
  listOf(iosArm64(), iosSimulatorArm64()).forEach { phone ->
    // What the Xcode project in iosApp/ builds into the app. Static: Firebase for iPhone cannot be linked otherwise.
    phone.binaries.framework {
      baseName = "Shared"
      isStatic = true
      binaryOption("bundleId", "com.kgtaxi.shared")
    }
  }

  sourceSets {
    commonMain.dependencies {
      api(libs.compose.runtime.mp)
      api(libs.compose.foundation.mp)
      api(libs.compose.ui.mp)
      api(libs.compose.material3.mp)
      api(libs.compose.icons.mp)
      api(libs.compose.resources.mp)
      implementation(libs.kotlinx.coroutines.core)
      implementation(libs.kotlinx.serialization.json)
      // The phone's own database and settings; both libraries work on iPhone too.
      api(libs.androidx.room.runtime)
      api(libs.androidx.datastore.preferences.core)
      api(libs.androidx.lifecycle.viewmodel)
    }
    androidMain.dependencies {
      implementation(libs.okhttp)
      implementation(libs.androidx.core.ktx)
      implementation(libs.androidx.browser)
      implementation(libs.androidx.activity.compose)
      implementation(libs.androidx.lifecycle.runtime.compose)
      implementation(libs.play.services.location)
      implementation(libs.kotlinx.coroutines.play.services)
      implementation(libs.androidx.camera.core)
      implementation(libs.androidx.camera.view)
      // The free street map.
      implementation(libs.osmdroid)
      // QR codes, and the check of a face photo on the phone itself.
      implementation(libs.zxing.core)
      implementation(libs.mlkit.face.detection)
    }
    iosMain.dependencies {
      implementation(libs.androidx.sqlite.bundled)
      implementation(libs.compose.backhandler.mp)
      // The database, sign-in, server calls, pushes and crash reports.
      implementation(libs.firebase.ios.firestore)
      implementation(libs.firebase.ios.auth)
      implementation(libs.firebase.ios.functions)
      implementation(libs.firebase.ios.messaging)
      implementation(libs.firebase.ios.crashlytics)
    }
  }
}

dependencies {
  add("kspAndroid", libs.androidx.room.compiler)
  add("kspIosArm64", libs.androidx.room.compiler)
  add("kspIosSimulatorArm64", libs.androidx.room.compiler)
}

compose.resources {
  // The app's own screens use the same pictures.
  publicResClass = true
  packageOfResClass = "com.kgtaxi.shared.res"
}
