import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.aistudio.apkade.kvrqmx"
    minSdk = 24
    targetSdk = 36
    versionCode = 1
    versionName = "1.0.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    vectorDrawables { useSupportLibrary = true }
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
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
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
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
  androidResources {
    noCompress += listOf("apk", "zip")
  }
  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
      excludes += "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
    }
  }
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      val roboRepoUrl = providers.systemProperty("robolectric.dependency.repo.url")
        .orElse("https://maven-central.storage-download.googleapis.com/maven2")
      all { test ->
        test.systemProperty("robolectric.dependency.repo.url", roboRepoUrl.get())
      }
    }
  }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

@DisableCachingByDefault(because = "Copies the compiled standalone player APK into assets")
abstract class PackagePlayerTemplateTask : DefaultTask() {
  @get:InputFile
  @get:PathSensitive(PathSensitivity.NAME_ONLY)
  abstract val sourceApk: RegularFileProperty

  @get:OutputDirectory
  abstract val outputDir: DirectoryProperty

  @TaskAction
  fun execute() {
    val templatesDir = File(outputDir.get().asFile, "templates")
    templatesDir.mkdirs()
    val dest = File(templatesDir, "apkade_player_base.apk")
    sourceApk.get().asFile.copyTo(dest, overwrite = true)
    logger.lifecycle("APKade: packaged standalone player template (${dest.length() / 1024} KB)")
  }
}

@DisableCachingByDefault(because = "Bundles commercial-friendly arm64-v8a and armeabi-v7a libretro cores at build time")
abstract class BundleLibretroCoresTask : DefaultTask() {
  @get:InputDirectory
  @get:Optional
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val localCoresDir: DirectoryProperty

  @get:OutputDirectory
  abstract val cacheDir: DirectoryProperty

  @get:OutputDirectory
  abstract val outputDir: DirectoryProperty

  private data class CoreEntry(
    val id: String,
    val remoteSoName: String,
    val packagedName: String,
    val bundleArm32: Boolean = true,
  )

  @TaskAction
  fun execute() {
    val rootOut = outputDir.get().asFile
    val outSystemDir = File(rootOut, "system").apply { mkdirs() }
    val cache = cacheDir.get().asFile.apply { mkdirs() }
    val localRoot = localCoresDir.orNull?.asFile

    // Commercial-compatible libretro cores (GPL / MPL-2.0 / Zlib only).
    // Non-commercial cores (Snes9x, Genesis Plus GX, PicoDrive, FBNeo, MAME 2003-Plus) are excluded.
    // citra is 64-bit only on buildbot; mame2016 32-bit is excluded to keep APK size reasonable.
    val cores = listOf(
      CoreEntry("fceumm", "fceumm_libretro_android.so", "libfceumm_libretro_android.so"),
      CoreEntry("gambatte", "gambatte_libretro_android.so", "libgambatte_libretro_android.so"),
      CoreEntry("mgba", "mgba_libretro_android.so", "libmgba_libretro_android.so"),
      CoreEntry("bsnes", "bsnes_libretro_android.so", "libbsnes_libretro_android.so"),
      CoreEntry("blastem", "blastem_libretro_android.so", "libblastem_libretro_android.so"),
      CoreEntry("gearsystem", "gearsystem_libretro_android.so", "libgearsystem_libretro_android.so"),
      CoreEntry("stella", "stella_libretro_android.so", "libstella_libretro_android.so"),
      CoreEntry("prosystem", "prosystem_libretro_android.so", "libprosystem_libretro_android.so"),
      CoreEntry("handy", "handy_libretro_android.so", "libhandy_libretro_android.so"),
      CoreEntry("mupen64plus_next_gles3", "mupen64plus_next_gles3_libretro_android.so", "libmupen64plus_next_gles3_libretro_android.so"),
      CoreEntry("pcsx_rearmed", "pcsx_rearmed_libretro_android.so", "libpcsx_rearmed_libretro_android.so"),
      CoreEntry("ppsspp", "ppsspp_libretro_android.so", "libppsspp_libretro_android.so"),
      CoreEntry("mame2016", "mame2016_libretro_android.so", "libmame2016_libretro_android.so", bundleArm32 = false),
      CoreEntry("melondsds", "melondsds_libretro_android.so", "libmelondsds_libretro_android.so"),
      CoreEntry("citra", "citra_libretro_android.so", "libcitra_libretro_android.so", bundleArm32 = false),
    )

    // Remove legacy raw .so files in cache root from older builds.
    cache.listFiles()?.filter { it.isFile && it.name.endsWith(".so") }?.forEach { it.delete() }

    for (abi in listOf("arm64-v8a", "armeabi-v7a")) {
      val outCoresDir = File(rootOut, "cores/$abi").apply { mkdirs() }
      val abiCache = File(cache, abi).apply { mkdirs() }
      val localAbiDir = localRoot?.let { dir ->
        val sub = File(dir, abi)
        if (sub.isDirectory) sub else if (abi == "arm64-v8a" && dir.isDirectory) dir else null
      }
      outCoresDir.listFiles()?.filter { it.isFile && it.name.endsWith(".so") }?.forEach { it.delete() }

      val bundled = mutableListOf<String>()
      val missing = mutableListOf<String>()
      val abiCores = if (abi == "armeabi-v7a") cores.filter { it.bundleArm32 } else cores

      for (core in abiCores) {
        val zipName = "${core.packagedName}.zip"
        val destZip = File(outCoresDir, zipName)
        val cachedZip = File(abiCache, zipName)
        val legacyCachedZip = if (abi == "arm64-v8a") File(cache, zipName) else null
        val localZip = localAbiDir?.let { File(it, zipName) }
        val localRaw = localAbiDir?.let { File(it, core.packagedName) }

        val candidate: File? = when {
          localZip != null && localZip.isFile && isValidCoreZip(localZip, core.remoteSoName, abi) -> localZip
          localRaw != null && localRaw.isFile && isValidElfForAbi(localRaw, abi) -> {
            wrapRawSoAsZip(localRaw, core.remoteSoName, cachedZip)
            cachedZip.takeIf { it.isFile }
          }
          cachedZip.isFile && isValidCoreZip(cachedZip, core.remoteSoName, abi) -> cachedZip
          legacyCachedZip != null && legacyCachedZip.isFile && isValidCoreZip(legacyCachedZip, core.remoteSoName, abi) -> {
            legacyCachedZip.copyTo(cachedZip, overwrite = true)
            cachedZip
          }
          else -> {
            val url = "https://buildbot.libretro.com/nightly/android/latest/$abi/${core.remoteSoName}.zip"
            if (downloadFile(url, cachedZip, maxZipBytes = 128L * 1024L * 1024L) &&
              isValidCoreZip(cachedZip, core.remoteSoName, abi)
            ) {
              cachedZip
            } else {
              cachedZip.delete()
              null
            }
          }
        }

        if (candidate != null) {
          if (!destZip.isFile || destZip.length() != candidate.length()) {
            candidate.copyTo(destZip, overwrite = true)
          }
          bundled += "\"${core.id}\":\"$zipName\""
          logger.lifecycle("APKade: bundled $abi core $zipName (${destZip.length() / 1024} KB)")
        } else {
          destZip.delete()
          missing += "\"${core.id}\""
          logger.warn("APKade: $abi core '${core.id}' unavailable during build; runtime will mark it unbundled.")
        }
      }

      val manifest = File(outCoresDir, "manifest.json")
      manifest.writeText(
        """{"abi":"$abi","bundled":{${bundled.joinToString(",")}},"missing":[${missing.joinToString(",")}]}"""
      )
    }

    // Open-source GPL-2.0+ PPSSPP UI/font assets (not a console BIOS).
    val ppssppAssetsCache = File(cache, "PPSSPP.zip")
    val ppssppAssetsDest = File(outSystemDir, "PPSSPP.zip")
    if (!ppssppAssetsCache.isFile || !isValidAssetZip(ppssppAssetsCache, "PPSSPP/")) {
      val ok = downloadFile(
        "https://buildbot.libretro.com/assets/system/PPSSPP.zip",
        ppssppAssetsCache,
        maxZipBytes = 32L * 1024L * 1024L,
      ) && isValidAssetZip(ppssppAssetsCache, "PPSSPP/")
      if (!ok) ppssppAssetsCache.delete()
    }
    if (ppssppAssetsCache.isFile) {
      if (!ppssppAssetsDest.isFile || ppssppAssetsDest.length() != ppssppAssetsCache.length()) {
        ppssppAssetsCache.copyTo(ppssppAssetsDest, overwrite = true)
      }
      logger.lifecycle("APKade: bundled open-source PPSSPP assets (${ppssppAssetsDest.length() / 1024} KB)")
    } else {
      ppssppAssetsDest.delete()
      logger.warn("APKade: PPSSPP open-source assets unavailable during build.")
    }
  }

  private fun downloadFile(urlStr: String, outFile: File, maxZipBytes: Long): Boolean {
    return try {
      val conn = (URI(urlStr).toURL().openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 60_000
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", "APKade-Build/1.0")
      }
      if (conn.responseCode != 200) {
        logger.warn("APKade: HTTP ${conn.responseCode} fetching $urlStr")
        return false
      }
      val tmp = File(outFile.parentFile, "${outFile.name}.tmp")
      var total = 0L
      conn.inputStream.use { raw ->
        FileOutputStream(tmp).use { fos ->
          val buf = ByteArray(32_768)
          while (true) {
            val read = raw.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxZipBytes) {
              tmp.delete()
              return false
            }
            fos.write(buf, 0, read)
          }
        }
      }
      if (outFile.exists()) outFile.delete()
      tmp.renameTo(outFile)
    } catch (e: Exception) {
      logger.warn("APKade: could not fetch $urlStr (${e.javaClass.simpleName}: ${e.message})")
      false
    }
  }

  private fun wrapRawSoAsZip(rawSo: File, entryName: String, outZip: File) {
    val tmp = File(outZip.parentFile, "${outZip.name}.tmp")
    ZipOutputStream(FileOutputStream(tmp)).use { zos ->
      zos.putNextEntry(ZipEntry(entryName))
      rawSo.inputStream().use { it.copyTo(zos, 32_768) }
      zos.closeEntry()
    }
    if (outZip.exists()) outZip.delete()
    tmp.renameTo(outZip)
  }

  private fun isValidCoreZip(zipFile: File, expectedSoName: String, abi: String): Boolean {
    return try {
      zipFile.inputStream().buffered().use { raw ->
        ZipInputStream(raw).use { zis ->
          var entry = zis.nextEntry
          while (entry != null) {
            val name = entry.name
            if (name.contains("..") || name.startsWith("/")) return false
            if (!entry.isDirectory && File(name).name == expectedSoName) {
              if (entry.size > 256L * 1024L * 1024L) return false
              val header = ByteArray(20)
              var off = 0
              while (off < 20) {
                val r = zis.read(header, off, 20 - off)
                if (r <= 0) return false
                off += r
              }
              return isElfHeaderForAbi(header, abi)
            }
            entry = zis.nextEntry
          }
        }
      }
      false
    } catch (_: Exception) {
      false
    }
  }

  private fun isValidAssetZip(zipFile: File, expectedPrefix: String): Boolean {
    return try {
      var sawPrefix = false
      zipFile.inputStream().buffered().use { raw ->
        ZipInputStream(raw).use { zis ->
          var entry = zis.nextEntry
          var count = 0
          while (entry != null && count < 2000) {
            count++
            val name = entry.name
            if (name.contains("..") || name.startsWith("/")) return false
            if (name.startsWith(expectedPrefix)) sawPrefix = true
            entry = zis.nextEntry
          }
        }
      }
      sawPrefix
    } catch (_: Exception) {
      false
    }
  }

  private fun isValidElfForAbi(file: File, abi: String): Boolean {
    if (file.length() < 20) return false
    val header = ByteArray(20)
    file.inputStream().use { if (it.read(header) < 20) return false }
    return isElfHeaderForAbi(header, abi)
  }

  private fun isElfHeaderForAbi(header: ByteArray, abi: String): Boolean {
    val isElf = header[0] == 0x7F.toByte() && header[1] == 'E'.code.toByte() &&
      header[2] == 'L'.code.toByte() && header[3] == 'F'.code.toByte()
    val isLittleEndian = header[5] == 1.toByte()
    val machine = (header[18].toInt() and 0xFF) or ((header[19].toInt() and 0xFF) shl 8)
    return when (abi) {
      "arm64-v8a" -> isElf && header[4] == 2.toByte() && isLittleEndian && machine == 0x00B7
      "armeabi-v7a" -> isElf && header[4] == 1.toByte() && isLittleEndian && machine == 0x0028
      else -> false
    }
  }
}

androidComponents {
  onVariants { variant ->
    val capName = variant.name.replaceFirstChar { it.uppercaseChar() }
    val localDir = layout.projectDirectory.dir("libs/cores")
    val coreCache = layout.buildDirectory.dir("apkadeCoreCache")
    val bundleCoresTask = tasks.register<BundleLibretroCoresTask>("bundleLibretroCores$capName") {
      if (localDir.asFile.exists()) {
        localCoresDir.set(localDir)
      }
      cacheDir.set(coreCache)
      outputDir.set(layout.buildDirectory.dir("generated/apkadeCoreAssets/${variant.name}"))
    }
    val playerTemplateTask = tasks.register<PackagePlayerTemplateTask>("packagePlayerTemplate$capName") {
      dependsOn(":player:assembleDebug")
      sourceApk.set(layout.projectDirectory.file("../player/build/outputs/apk/debug/player-debug.apk"))
      outputDir.set(layout.buildDirectory.dir("generated/apkadeTemplateAssets/${variant.name}"))
    }
    variant.sources.assets?.addGeneratedSourceDirectory(
      bundleCoresTask,
      BundleLibretroCoresTask::outputDir,
    )
    variant.sources.assets?.addGeneratedSourceDirectory(
      playerTemplateTask,
      PackagePlayerTemplateTask::outputDir,
    )
  }
}

// Unused template dependencies remain commented out to minimize APK size.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  // implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.coil.compose)
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.apksig)
  // implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  // implementation(libs.firebase.firestore)
  // implementation(libs.firebase.auth)
  // implementation(libs.androidx.credentials)
  // implementation(libs.androidx.credentials.play.services)
  // implementation(libs.googleid)
  // implementation(libs.firebase.appcheck.recaptcha)
  // implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  // implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  // implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  // implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}
