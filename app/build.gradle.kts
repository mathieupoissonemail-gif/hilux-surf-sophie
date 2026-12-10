plugins { id("com.android.application") }
android {
 namespace = "nz.sophie.companion"
 compileSdk = 35
 ndkVersion = "27.2.12479018"
 defaultConfig {
  applicationId = "nz.sophie.companion"
  minSdk = 26
  targetSdk = 35
  versionCode = 1
  versionName = "0.1"
  ndk { abiFilters += "arm64-v8a" }
 }
 externalNativeBuild {
  cmake {
   path = file("src/main/cpp/CMakeLists.txt")
   version = "3.22.1"
  }
 }
}
