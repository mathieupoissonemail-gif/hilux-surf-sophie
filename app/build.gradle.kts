plugins { id("com.android.application") }
android {
 namespace = "nz.sophie.companion"
 compileSdk = 35
 ndkVersion = "27.2.12479018"
 defaultConfig {
  applicationId = "nz.sophie.companion"
  minSdk = 26
  targetSdk = 35
  versionCode = 5
  versionName = "0.5"
  ndk { abiFilters += "arm64-v8a" }
 }
 signingConfigs {
  create("sophiePermanent") {
   storeFile = rootProject.file("sophie-signing.jks")
   storePassword = System.getenv("SOPHIE_KEYSTORE_PASSWORD")
   keyAlias = "sophie"
   keyPassword = System.getenv("SOPHIE_KEYSTORE_PASSWORD")
  }
 }
 buildTypes { getByName("debug") { if (System.getenv("SOPHIE_KEYSTORE_PASSWORD") != null) signingConfig = signingConfigs.getByName("sophiePermanent") } }
 externalNativeBuild {
  cmake {
   path = file("src/main/cpp/CMakeLists.txt")
   version = "3.22.1"
  }
 }
}

dependencies { implementation("com.alphacephei:vosk-android:0.3.47"); implementation("net.java.dev.jna:jna:5.13.0@aar") }
