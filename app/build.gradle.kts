import java.io.File
import java.net.URI
import java.util.zip.ZipFile
plugins { id("com.android.application") }
android {
 namespace = "nz.sophie.companion"
 compileSdk = 35
 ndkVersion = "27.2.12479018"
 defaultConfig {
  applicationId = "nz.sophie.companion"
  minSdk = 26
  targetSdk = 35
  versionCode = 10
  versionName = "0.10"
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

val sherpaAar = layout.buildDirectory.file("dependencies/sherpa-onnx-1.12.21.aar")
val fetchSherpaOnnx = tasks.register("fetchSherpaOnnx") {
 outputs.file(sherpaAar)
 doLast {
  val dest = sherpaAar.get().asFile
  dest.parentFile.mkdirs()
  val tmp = File(dest.parentFile, dest.name + ".tmp")
  try {
   val connection = URI("https://huggingface.co/csukuangfj/sherpa-onnx-libs/resolve/main/android/aar/sherpa-onnx-1.12.21.aar").toURL().openConnection()
   connection.connectTimeout = 30000
   connection.readTimeout = 120000
   connection.getInputStream().use { input -> tmp.outputStream().use { input.copyTo(it) } }
   ZipFile(tmp).use { zip ->
    check(zip.getEntry("classes.jar") != null)
    check(zip.getEntry("jni/arm64-v8a/libsherpa-onnx-jni.so") != null)
   }
   check(tmp.renameTo(dest))
  } finally { tmp.delete() }
 }
}
dependencies {
 implementation(files(sherpaAar).builtBy(fetchSherpaOnnx))
 implementation("org.jetbrains.kotlin:kotlin-stdlib:1.9.24")
}

val piperArchive = layout.buildDirectory.file("dependencies/espeak-ng-data.tar.bz2")
val piperAssets = layout.buildDirectory.dir("generated/piperAssets")
val fetchPiperData = tasks.register("fetchPiperData") {
 outputs.file(piperArchive)
 doLast {
  val dest = piperArchive.get().asFile
  dest.parentFile.mkdirs()
  val tmp = File(dest.parentFile, dest.name + ".tmp")
  try {
   val conn = URI("https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/espeak-ng-data.tar.bz2").toURL().openConnection()
   conn.connectTimeout = 30000
   conn.readTimeout = 120000
   conn.getInputStream().use { input -> tmp.outputStream().use { input.copyTo(it) } }
   check(tmp.renameTo(dest))
  } finally { tmp.delete() }
 }
}
val preparePiperData = tasks.register<Sync>("preparePiperData") {
 dependsOn(fetchPiperData)
 from({ tarTree(resources.bzip2(piperArchive.get().asFile)) })
 into(piperAssets)
 doLast {
  check(piperAssets.get().file("espeak-ng-data/phondata").asFile.isFile)
  check(piperAssets.get().file("espeak-ng-data/en_dict").asFile.isFile)
 }
}
android.sourceSets.getByName("main").assets.srcDir(piperAssets)
tasks.named("preBuild").configure { dependsOn(preparePiperData) }

// Vendored MIT-licensed Felix Palmer Android Visualizer source.
android.sourceSets.getByName("main").java.srcDir(rootProject.file("third_party/android-visualizer/src"))
