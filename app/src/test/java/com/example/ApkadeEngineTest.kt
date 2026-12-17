package com.example

import com.example.data.apk.AlignedApkWriter
import com.example.data.apk.BinaryXmlPatcher
import com.example.domain.detector.RomDetector
import com.example.domain.model.ConsoleSystem
import com.example.domain.model.DetectionMethod
import com.example.domain.model.SelectedGameFile
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ApkadeEngineTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun detectsNesInesAndNes2Headers() {
        val ines = byteArrayOf('N'.code.toByte(), 'E'.code.toByte(), 'S'.code.toByte(), 0x1A, 1, 1, 0, 0)
        val r1 = RomDetector.detectFromBytes(ines, "demo.bin")
        assertEquals(ConsoleSystem.NES, r1.system)
        assertEquals(DetectionMethod.HEADER, r1.method)
        assertEquals(99, r1.confidence)

        val nes2 = byteArrayOf('N'.code.toByte(), 'E'.code.toByte(), 'S'.code.toByte(), 0x1A, 1, 1, 0, 0x08)
        val r2 = RomDetector.detectFromBytes(nes2, "homebrew.nes")
        assertEquals(ConsoleSystem.NES, r2.system)
        assertEquals("NES 2.0", r2.detailNote)
    }

    @Test
    fun detectsGbAndGbaWithLogoAndTitle() {
        val gba = ByteArray(0x100)
        val logo = byteArrayOf(
            0x24, 0xFF.toByte(), 0xAE.toByte(), 0x51,
            0x69, 0x9A.toByte(), 0xA2.toByte(), 0x21,
            0x3D, 0x84.toByte(), 0x82.toByte(), 0x0A,
            0x84.toByte(), 0xE4.toByte(), 0x09, 0xAD.toByte(),
        )
        System.arraycopy(logo, 0, gba, 0x0004, logo.size)
        val titleBytes = "HOMEBREW".toByteArray(StandardCharsets.US_ASCII)
        System.arraycopy(titleBytes, 0, gba, 0x00A0, titleBytes.size)
        gba[0x00B2] = 0x96.toByte()

        val rGba = RomDetector.detectFromBytes(gba, "mystery.dat")
        assertEquals(ConsoleSystem.GBA, rGba.system)
        assertEquals("HOMEBREW", rGba.headerTitle)

        val gbc = ByteArray(0x0160)
        val gbLogo = byteArrayOf(
            0xCE.toByte(), 0xED.toByte(), 0x66, 0x66,
            0xCC.toByte(), 0x0D, 0x00, 0x0B,
            0x03, 0x73, 0x00, 0x83.toByte(),
            0x00, 0x0C, 0x00, 0x0D,
        )
        System.arraycopy(gbLogo, 0, gbc, 0x0104, gbLogo.size)
        gbc[0x0143] = 0x80.toByte()
        val rGb = RomDetector.detectFromBytes(gbc, "game.gbc")
        assertEquals(ConsoleSystem.GB_GBC, rGb.system)
        assertEquals("Game Boy Color", rGb.detailNote)
    }

    @Test
    fun detectsRomInsideZipAndBlocksZipSlip() {
        assertFalse(RomDetector.isSafeZipEntryName("../../etc/passwd"))
        assertFalse(RomDetector.isSafeZipEntryName("/abs/game.nes"))
        assertTrue(RomDetector.isSafeZipEntryName("roms/game.nes"))

        val zipFile: File = tempFolder.newFile("bundle.zip")
        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            zos.putNextEntry(ZipEntry("readme.txt"))
            zos.write("hello".toByteArray())
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("inner/brew.nes"))
            zos.write(byteArrayOf('N'.code.toByte(), 'E'.code.toByte(), 'S'.code.toByte(), 0x1A, 1, 0, 0, 0))
            zos.closeEntry()
        }
        val res = RomDetector.detectFile(zipFile)
        assertEquals(ConsoleSystem.NES, res.system)
        assertEquals("inner/brew.nes", res.zipEntryName)
        assertEquals(DetectionMethod.HEADER, res.method)
    }

    @Test
    fun validatesExtensionFallbackAndPackageId() {
        val snes = RomDetector.detectFromBytes(ByteArray(32), "sample.sfc")
        assertEquals(ConsoleSystem.SNES, snes.system)
        assertEquals(DetectionMethod.EXTENSION, snes.method)

        val unknown = RomDetector.detectFromBytes(ByteArray(16), "notes.txt")
        assertNull(unknown.system)

        val pkg = RomDetector.generatePackageId("123 Super Adventure!", "ab12cd34")
        assertTrue("Expected valid package ID, got $pkg", RomDetector.isValidPackageId(pkg))
        assertFalse(RomDetector.isValidPackageId("Invalid.Pkg"))
    }

    @Test
    fun detectsPs1PspDiscBundlesAndResolvesCompanionCores() {
        assertEquals(12, ConsoleSystem.supportedSystems.size)
        assertEquals(15, ConsoleSystem.allCoreSpecs.size)
        assertEquals(
            listOf(ConsoleSystem.PS1, ConsoleSystem.PSP, ConsoleSystem.GB_GBC, ConsoleSystem.GBA),
            ConsoleSystem.orderedShowcase.take(4),
        )

        // PS1 ISO-9660 primary volume descriptor
        val ps1Iso = ByteArray(0x8100).apply {
            System.arraycopy("PLAYSTATION".toByteArray(StandardCharsets.US_ASCII), 0, this, 0x8008, 11)
            System.arraycopy("CRASH_DEMO".toByteArray(StandardCharsets.US_ASCII), 0, this, 0x8028, 10)
        }
        val rPs1 = RomDetector.detectFromBytes(ps1Iso, "disc.iso")
        assertEquals(ConsoleSystem.PS1, rPs1.system)
        assertEquals(DetectionMethod.HEADER, rPs1.method)

        // PS1 EBOOT PBP vs PSP homebrew PBP
        val ps1Pbp = ByteArray(0x100).apply {
            this[0] = 0; this[1] = 'P'.code.toByte(); this[2] = 'B'.code.toByte(); this[3] = 'P'.code.toByte()
            System.arraycopy("PSISOIMG0000".toByteArray(StandardCharsets.US_ASCII), 0, this, 0x40, 12)
        }
        assertEquals(ConsoleSystem.PS1, RomDetector.detectFromBytes(ps1Pbp, "EBOOT.PBP").system)

        val pspPbp = byteArrayOf(0, 'P'.code.toByte(), 'B'.code.toByte(), 'P'.code.toByte(), 0, 0, 1, 0)
        assertEquals(ConsoleSystem.PSP, RomDetector.detectFromBytes(pspPbp, "EBOOT.PBP").system)

        // PSP CISO / ZISO / UMD ISO
        assertEquals(ConsoleSystem.PSP, RomDetector.detectFromBytes("CISO".toByteArray(), "g.cso").system)
        assertEquals(ConsoleSystem.PSP, RomDetector.detectFromBytes("ZISO".toByteArray(), "g.zso").system)
        val pspIso = ByteArray(0x8100).apply {
            System.arraycopy("PSP GAME".toByteArray(StandardCharsets.US_ASCII), 0, this, 0x8008, 8)
            System.arraycopy("UMD_TITLE".toByteArray(StandardCharsets.US_ASCII), 0, this, 0x8028, 9)
        }
        val rPsp = RomDetector.detectFromBytes(pspIso, "game.iso")
        assertEquals(ConsoleSystem.PSP, rPsp.system)
        assertEquals(DetectionMethod.HEADER, rPsp.method)

        // PS1 CUE + BIN ZIP bundle
        val discZip = tempFolder.newFile("ps1_disc.zip")
        ZipOutputStream(FileOutputStream(discZip)).use { zos ->
            zos.putNextEntry(ZipEntry("MyGame.cue"))
            zos.write("FILE \"MyGame.bin\" BINARY\n  TRACK 01 MODE2/2352\n    INDEX 01 00:00:00\n".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("MyGame.bin"))
            zos.write(ByteArray(2352))
            zos.closeEntry()
        }
        val rDisc = RomDetector.detectFile(discZip)
        assertEquals(ConsoleSystem.PS1, rDisc.system)
        assertTrue("Expected isDiscZipBundle=true", rDisc.isDiscZipBundle)
        assertEquals("MyGame.cue", rDisc.zipEntryName)

        // Companion core resolution
        assertEquals("blastem", ConsoleSystem.SEGA.resolveCoreForRom("sonic.md").coreId)
        assertEquals("gearsystem", ConsoleSystem.SEGA.resolveCoreForRom("sonic.gg").coreId)
        assertEquals("gearsystem", ConsoleSystem.SEGA.resolveCoreForRom("alex.sms").coreId)
        assertEquals("stella", ConsoleSystem.ATARI.resolveCoreForRom("pitfall.a26").coreId)
        assertEquals("prosystem", ConsoleSystem.ATARI.resolveCoreForRom("ball.a78").coreId)
        assertEquals("handy", ConsoleSystem.ATARI.resolveCoreForRom("chips.lnx").coreId)
    }

    @Test
    fun patchesBinaryXmlUtf8AndUtf16IncludingArabicLabel() {
        val sampleStrings = listOf(
            "manifest",
            BinaryXmlPatcher.TEMPLATE_PACKAGE,
            "${BinaryXmlPatcher.TEMPLATE_PACKAGE}.fileprovider",
            BinaryXmlPatcher.TEMPLATE_LABEL_PLACEHOLDER,
            "com.apkade.player.StandaloneGameActivity",
        )
        for (utf8 in listOf(true, false)) {
            val rawAxml = buildSyntheticAxml(sampleStrings, utf8 = utf8)
            val patched = BinaryXmlPatcher.patchManifest(
                axmlBytes = rawAxml,
                newPackageName = "com.apkade.game.quest_9f2a10",
                newAppLabel = "مغامرتي",
            )
            val decoded = BinaryXmlPatcher.readStringPool(patched)
            assertEquals("manifest", decoded[0])
            assertEquals("com.apkade.game.quest_9f2a10", decoded[1])
            assertEquals("com.apkade.game.quest_9f2a10.fileprovider", decoded[2])
            assertEquals("مغامرتي", decoded[3])
            assertEquals("com.apkade.player.StandaloneGameActivity", decoded[4])
            val totalSize = ByteBuffer.wrap(patched).order(ByteOrder.LITTLE_ENDIAN).getInt(4)
            assertEquals(patched.size, totalSize)
        }
    }

    @Test
    fun alignedApkWriterAlignsResourcesTo4AndSoTo16384() {
        val baos = ByteArrayOutputStream()
        AlignedApkWriter(baos).use { writer ->
            writer.writeDeflated("AndroidManifest.xml", ByteArray(77) { 1 })
            writer.writeStored("resources.arsc", ByteArray(123) { 2 }, AlignedApkWriter.ALIGN_DEFAULT)
            writer.writeStored("lib/arm64-v8a/libtest.so", ByteArray(512) { 3 }, AlignedApkWriter.ALIGN_SO)
        }
        val bytes = baos.toByteArray()
        val offsets = findStoredDataOffsets(bytes)
        assertTrue(offsets.containsKey("resources.arsc"))
        assertTrue(offsets.containsKey("lib/arm64-v8a/libtest.so"))
        assertEquals(0L, offsets.getValue("resources.arsc") % 4L)
        assertEquals(0L, offsets.getValue("lib/arm64-v8a/libtest.so") % 16_384L)
        assertTrue(AlignedApkWriter.isOldSignatureEntry("META-INF/CERT.RSA"))
        assertTrue(AlignedApkWriter.isOldSignatureEntry("META-INF/MANIFEST.MF"))
        assertFalse(AlignedApkWriter.isOldSignatureEntry("META-INF/services/foo"))
    }

    @Test
    fun patchesAlignsSignsAndVerifiesRealPlayerTemplateApk() {
        val templateApk = File("../player/build/outputs/apk/debug/player-debug.apk")
        val debugKeystore = File("../debug.keystore")
        val coreZip = File("build/apkadeCoreCache/arm64-v8a/libfceumm_libretro_android.so.zip")
        assertTrue("Expected compiled player template at ${templateApk.absolutePath}", templateApk.isFile)
        assertTrue("Expected debug.keystore at ${debugKeystore.absolutePath}", debugKeystore.isFile)
        assertTrue("Expected cached FCEUmm arm64 core zip at ${coreZip.absolutePath}", coreZip.isFile)
        val coreFile = tempFolder.newFile("libfceumm_libretro_android.so")
        extractSoFromZip(coreZip, coreFile)

        val newPkg = "com.apkade.game.quest_9f2a10"
        val newLabel = "مغامرتي"
        val newVersionName = "2.3.1"
        val newVersionCode = 42
        val fakePng = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 0x0D, 0x0A, 0x1A, 0x0A)
        val alignedApk = tempFolder.newFile("aligned.apk")
        val signedApk = tempFolder.newFile("signed.apk")

        val sampleRom = ByteArray(16 + 16_384).apply {
            this[0] = 'N'.code.toByte()
            this[1] = 'E'.code.toByte()
            this[2] = 'S'.code.toByte()
            this[3] = 0x1A
            this[4] = 1
        }
        val payloadJson = """{"schemaVersion":1,"gameId":"g1","title":"$newLabel","packageId":"$newPkg","systemId":"nes","systemShortName":"NES","coreLibrary":"libfceumm_libretro_android.so","coreName":"FCEUmm","coreLicense":"GPL-2.0+","romAssetName":"game.nes","nativeAspectRatio":1.3333,"graphics":{"resolutionScale":2,"shader":"SMOOTH","aspectRatio":"ORIGINAL","frameSkip":0,"fastForwardSpeed":2,"showFps":false,"lowLatencyAudio":true,"autoSaveOnPause":true},"controls":{"useAnalogStick":true,"hapticsEnabled":true,"controls":[],"gamepadBindings":{}}}"""

        var replacedIcons = 0
        FileOutputStream(alignedApk).use { fos ->
            AlignedApkWriter(fos).use { writer ->
                java.util.zip.ZipInputStream(templateApk.inputStream().buffered()).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val name = entry.name
                        if (!entry.isDirectory &&
                            RomDetector.isSafeZipEntryName(name) &&
                            !AlignedApkWriter.isOldSignatureEntry(name) &&
                            !(name.startsWith("lib/") && !name.startsWith("lib/arm64-v8a/"))
                        ) {
                            when {
                                name == "AndroidManifest.xml" -> {
                                    val patched = BinaryXmlPatcher.patchManifest(
                                        axmlBytes = zis.readBytes(),
                                        newPackageName = newPkg,
                                        newAppLabel = newLabel,
                                        newVersionName = newVersionName,
                                        newVersionCode = newVersionCode,
                                    )
                                    writer.writeDeflated(name, patched)
                                }
                                name == "resources.arsc" -> {
                                    val patched = BinaryXmlPatcher.patchResourcesArscPackageName(zis.readBytes(), newPkg)
                                    writer.writeStored(name, patched, AlignedApkWriter.ALIGN_DEFAULT)
                                }
                                name.startsWith("res/mipmap-") && name.endsWith(".png") -> {
                                    replacedIcons++
                                    writer.writeStored(name, fakePng, AlignedApkWriter.ALIGN_DEFAULT)
                                }
                                name.endsWith(".so") -> {
                                    writer.writeStored(name, zis.readBytes(), AlignedApkWriter.ALIGN_SO)
                                }
                                entry.method == ZipEntry.STORED -> {
                                    writer.writeStored(name, zis.readBytes(), AlignedApkWriter.ALIGN_DEFAULT)
                                }
                                else -> {
                                    writer.writeDeflated(name, zis.readBytes())
                                }
                            }
                        }
                        entry = zis.nextEntry
                    }
                }
                writer.writeDeflated("assets/apkade/config.json", payloadJson.toByteArray(StandardCharsets.UTF_8))
                writer.writeDeflated("assets/apkade/game.nes", sampleRom)
                writer.writeStoredFromFile("lib/arm64-v8a/libfceumm_libretro_android.so", coreFile, AlignedApkWriter.ALIGN_SO)
            }
        }
        assertEquals("Expected all 20 template mipmap PNGs (incl. adaptive fg/bg) replaced", 20, replacedIcons)

        // Sign with Android apksig using RSA key from debug.keystore
        val ks = java.security.KeyStore.getInstance("JKS").apply {
            debugKeystore.inputStream().use { load(it, "android".toCharArray()) }
        }
        val key = ks.getKey("androiddebugkey", "android".toCharArray()) as java.security.PrivateKey
        val cert = ks.getCertificate("androiddebugkey") as java.security.cert.X509Certificate
        val signerConfig = com.android.apksig.ApkSigner.SignerConfig.Builder("APKADE", key, listOf(cert)).build()
        com.android.apksig.ApkSigner.Builder(listOf(signerConfig))
            .setMinSdkVersion(24)
            .setV1SigningEnabled(true)
            .setV2SigningEnabled(true)
            .setV3SigningEnabled(true)
            .setInputApk(alignedApk)
            .setOutputApk(signedApk)
            .build()
            .sign()

        // Verify v2 & v3 signatures for minSdk 24..36 (API 24+ validates v2/v3 over v1)
        val verification = com.android.apksig.ApkVerifier.Builder(signedApk)
            .setMinCheckedPlatformVersion(24)
            .setMaxCheckedPlatformVersion(36)
            .build()
            .verify()
        assertTrue(
            "APK signature verification failed: ${verification.allErrors}",
            verification.isVerified && verification.allErrors.isEmpty(),
        )
        assertTrue("Expected v2 signature", verification.isVerifiedUsingV2Scheme)
        assertTrue("Expected v3 signature", verification.isVerifiedUsingV3Scheme)

        // Confirm v1 JAR signature also validates for legacy API 23
        val v1Verification = com.android.apksig.ApkVerifier.Builder(signedApk)
            .setMinCheckedPlatformVersion(23)
            .setMaxCheckedPlatformVersion(23)
            .build()
            .verify()
        assertTrue("Expected v1 signature valid at API 23: ${v1Verification.allErrors}", v1Verification.isVerifiedUsingV1Scheme)

        // Inspect patched manifest and alignment inside the final signed APK
        val offsets = findStoredDataOffsets(signedApk)
        assertEquals("resources.arsc must be 4-byte aligned", 0L, offsets.getValue("resources.arsc") % 4L)
        assertEquals("liblibretrodroid.so must be 16KB aligned", 0L, offsets.getValue("lib/arm64-v8a/liblibretrodroid.so") % 16_384L)
        assertEquals("libfceumm_libretro_android.so must be 16KB aligned", 0L, offsets.getValue("lib/arm64-v8a/libfceumm_libretro_android.so") % 16_384L)

        java.util.zip.ZipFile(signedApk).use { zf ->
            val manifestBytes = zf.getInputStream(zf.getEntry("AndroidManifest.xml")).use { it.readBytes() }
            val pool = BinaryXmlPatcher.readStringPool(manifestBytes)
            assertTrue("New package missing from manifest", newPkg in pool)
            assertTrue("Arabic label missing from manifest", newLabel in pool)
            assertFalse(
                "Template package leaked into manifest: ${pool.filter { it.contains(BinaryXmlPatcher.TEMPLATE_PACKAGE) }}",
                pool.any { it.contains(BinaryXmlPatcher.TEMPLATE_PACKAGE) },
            )
            assertFalse("Label placeholder leaked into manifest", BinaryXmlPatcher.TEMPLATE_LABEL_PLACEHOLDER in pool)
            assertFalse("Version placeholder leaked into manifest", BinaryXmlPatcher.TEMPLATE_VERSION_NAME_PLACEHOLDER in pool)
            assertTrue("Patched versionName missing from manifest", newVersionName in pool)
            assertTrue(
                "Expected permission prefix rewritten",
                "$newPkg.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION" in pool,
            )
            assertTrue(
                "Expected startup authority rewritten",
                "$newPkg.androidx-startup" in pool,
            )
            assertTrue("Expected adaptive ic_launcher.xml retained", zf.getEntry("res/mipmap-anydpi-v26/ic_launcher.xml") != null)
            assertTrue("Expected adaptive ic_launcher_round.xml retained", zf.getEntry("res/mipmap-anydpi-v26/ic_launcher_round.xml") != null)
            assertTrue("Expected config.json in APK", zf.getEntry("assets/apkade/config.json") != null)
            assertTrue("Expected game.nes in APK", zf.getEntry("assets/apkade/game.nes") != null)
            assertTrue("Expected FCEUmm core in APK", zf.getEntry("lib/arm64-v8a/libfceumm_libretro_android.so") != null)
            assertTrue("Expected LibretroDroid in APK", zf.getEntry("lib/arm64-v8a/liblibretrodroid.so") != null)

            // Verify resources.arsc package chunk was patched in place
            val arscBytes = zf.getInputStream(zf.getEntry("resources.arsc")).use { it.readBytes() }
            val arscText = String(arscBytes, StandardCharsets.UTF_16LE)
            assertTrue("Patched package missing from resources.arsc", arscText.contains(newPkg))
            assertTrue("Expected v1 MANIFEST.MF", zf.getEntry("META-INF/MANIFEST.MF") != null)
            assertTrue("Expected v1 APKADE.SF", zf.getEntry("META-INF/APKADE.SF") != null)
            assertTrue("Expected v1 APKADE.RSA", zf.getEntry("META-INF/APKADE.RSA") != null)
        }

        // Cross-check with official Android SDK tools when installed
        val sdkRoot = System.getenv("ANDROID_SDK_ROOT") ?: System.getenv("ANDROID_HOME")
        val buildTools = sdkRoot?.let { File(it, "build-tools").listFiles()?.filter(File::isDirectory)?.maxByOrNull(File::getName) }
        if (buildTools != null) {
            val aapt2 = File(buildTools, "aapt2")
            if (aapt2.canExecute()) {
                val (code, out) = runTool(aapt2.absolutePath, "dump", "badging", signedApk.absolutePath)
                assertEquals("aapt2 dump badging failed: $out", 0, code)
                assertTrue("aapt2 missing patched package: $out", out.contains("name='$newPkg'"))
                assertTrue("aapt2 missing patched versionCode: $out", out.contains("versionCode='$newVersionCode'"))
                assertTrue("aapt2 missing patched versionName: $out", out.contains("versionName='$newVersionName'"))
                assertTrue("aapt2 missing Arabic label: $out", out.contains("application-label:'$newLabel'"))
                assertTrue("aapt2 missing launcher activity: $out", out.contains("name='com.apkade.player.StandaloneGameActivity'"))
                assertTrue("aapt2 missing arm64-v8a ABI: $out", out.contains("arm64-v8a"))
                assertFalse("aapt2 saw leaked template package: $out", out.contains(BinaryXmlPatcher.TEMPLATE_PACKAGE))
                assertFalse("aapt2 saw leaked label placeholder: $out", out.contains(BinaryXmlPatcher.TEMPLATE_LABEL_PLACEHOLDER))
                assertFalse("aapt2 saw leaked version placeholder: $out", out.contains(BinaryXmlPatcher.TEMPLATE_VERSION_NAME_PLACEHOLDER))

                val (xCode, xOut) = runTool(aapt2.absolutePath, "dump", "xmltree", signedApk.absolutePath, "--file", "AndroidManifest.xml")
                assertEquals("aapt2 dump xmltree failed: $xOut", 0, xCode)
                assertTrue("xmltree missing rewritten permission", xOut.contains("$newPkg.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"))
                assertTrue("xmltree missing rewritten startup authority", xOut.contains("$newPkg.androidx-startup"))
            }
            val zipalign = File(buildTools, "zipalign")
            if (zipalign.canExecute()) {
                val (zCode, zOut) = runTool(zipalign.absolutePath, "-c", "-P", "16", "4", signedApk.absolutePath)
                assertEquals("zipalign -c -P 16 4 failed: $zOut", 0, zCode)
            }
            val apksigner = File(buildTools, "apksigner")
            if (apksigner.canExecute()) {
                val (sCode, sOut) = runTool(apksigner.absolutePath, "verify", "--min-sdk-version", "24", signedApk.absolutePath)
                assertEquals("apksigner verify failed: $sOut", 0, sCode)
            }
        }
    }

    @Test
    fun verifiesAllFifteenCoresAndSystemAssetsAndPs1PspPackaging() {
        val cacheDir = File("build/apkadeCoreCache")
        val templateApk = File("../player/build/outputs/apk/debug/player-debug.apk")
        val debugKeystore = File("../debug.keystore")
        assertTrue("Expected cache dir", cacheDir.isDirectory)
        assertTrue("Expected player template", templateApk.isFile)

        val arm64Dir = File(cacheDir, "arm64-v8a")
        // Verify all 15 commercial-friendly cores are valid ELF64 AArch64 inside their zips
        for (core in ConsoleSystem.allCoreSpecs) {
            val zip = File(arm64Dir, "${core.libraryName}.zip")
            assertTrue("Missing cached core zip: ${zip.name}", zip.isFile && zip.length() > 1024L)
            java.util.zip.ZipFile(zip).use { zf ->
                val soEntry = zf.entries().asSequence().firstOrNull { !it.isDirectory && it.name.endsWith(".so") }
                assertTrue("No .so inside ${zip.name}", soEntry != null)
                val hdr = ByteArray(20)
                val read = zf.getInputStream(soEntry!!).use { it.read(hdr) }
                assertEquals("Short ELF header in ${zip.name}", 20, read)
                assertEquals(0x7F.toByte(), hdr[0])
                assertEquals('E'.code.toByte(), hdr[1])
                assertEquals('L'.code.toByte(), hdr[2])
                assertEquals('F'.code.toByte(), hdr[3])
                assertEquals("Expected ELF64 in ${zip.name}", 2.toByte(), hdr[4])
                val machine = (hdr[18].toInt() and 0xFF) or ((hdr[19].toInt() and 0xFF) shl 8)
                assertEquals("Expected AArch64 (183) in ${zip.name}", 183, machine)
            }
        }

        val ppssppAssets = File(cacheDir, "PPSSPP.zip")
        assertTrue("Missing cached PPSSPP.zip open-source assets", ppssppAssets.isFile && ppssppAssets.length() > 100_000L)

        // Package, sign, and verify PS1 (stored core <= 8 MB + stored CHD + optional BIOS)
        val ps1Core = tempFolder.newFile("libpcsx_rearmed_libretro_android.so")
        extractSoFromZip(File(arm64Dir, "libpcsx_rearmed_libretro_android.so.zip"), ps1Core)
        val sampleChd = tempFolder.newFile("sample.chd").apply { writeBytes("MComprHD".toByteArray() + ByteArray(4096)) }
        val sampleBios = tempFolder.newFile("scph5501.bin").apply { writeBytes(ByteArray(1024) { 0x42 }) }
        val ps1Signed = packageAndSignSample(
            templateApk = templateApk,
            debugKeystore = debugKeystore,
            pkg = "com.apkade.game.ps1_demo_01",
            label = "PS1 Demo",
            coreLibName = "libpcsx_rearmed_libretro_android.so",
            coreFile = ps1Core,
            deflateCore = false,
            romEntryName = "assets/apkade/game.chd",
            romFile = sampleChd,
            extraStoredFiles = mapOf("assets/apkade/bios/scph5501.bin" to sampleBios),
        )
        val ps1Offsets = findStoredDataOffsets(ps1Signed)
        assertEquals(0L, ps1Offsets.getValue("lib/arm64-v8a/libpcsx_rearmed_libretro_android.so") % 16_384L)
        assertEquals(0L, ps1Offsets.getValue("assets/apkade/game.chd") % 4L)
        assertEquals(0L, ps1Offsets.getValue("assets/apkade/bios/scph5501.bin") % 4L)

        // Package, sign, and verify PSP (deflated core > 8 MB + stored PPSSPP.zip + stored CSO)
        val pspCore = tempFolder.newFile("libppsspp_libretro_android.so")
        extractSoFromZip(File(arm64Dir, "libppsspp_libretro_android.so.zip"), pspCore)
        assertTrue("Expected PPSSPP core > 8 MB", pspCore.length() > 8L * 1024L * 1024L)
        val sampleCso = tempFolder.newFile("sample.cso").apply { writeBytes("CISO".toByteArray() + ByteArray(4096)) }
        val pspSigned = packageAndSignSample(
            templateApk = templateApk,
            debugKeystore = debugKeystore,
            pkg = "com.apkade.game.psp_demo_01",
            label = "PSP Demo",
            coreLibName = "libppsspp_libretro_android.so",
            coreFile = pspCore,
            deflateCore = true,
            romEntryName = "assets/apkade/game.cso",
            romFile = sampleCso,
            extraStoredFiles = mapOf("assets/apkade/system_assets.zip" to ppssppAssets),
        )
        val pspOffsets = findStoredDataOffsets(pspSigned)
        assertEquals(0L, pspOffsets.getValue("assets/apkade/system_assets.zip") % 4L)
        assertEquals(0L, pspOffsets.getValue("assets/apkade/game.cso") % 4L)
        java.util.zip.ZipFile(pspSigned).use { zf ->
            val e = zf.getEntry("lib/arm64-v8a/libppsspp_libretro_android.so")
            assertTrue("Expected PPSSPP core inside signed APK", e != null)
            assertEquals("Expected PPSSPP core stored DEFLATED", ZipEntry.DEFLATED, e!!.method)
        }
    }

    @Test
    fun validatesDiscCompanionFilesAndRejectsPathTraversal() {
        val dir = tempFolder.newFolder("disc_check")
        val cue = File(dir, "game.cue").apply { writeText("FILE \"track01.bin\" BINARY\n  TRACK 01 MODE2/2352\n") }
        val bin = File(dir, "track01.bin").apply { writeBytes(ByteArray(2352)) }
        val validCue = RomDetector.validateDiscFiles(
            listOf(
                SelectedGameFile(cue.absolutePath, "game.cue", cue.length()),
                SelectedGameFile(bin.absolutePath, "track01.bin", bin.length()),
            )
        )
        assertFalse(validCue.hasBlockingIssues)
        assertEquals(1, validCue.referencedCount)
        assertEquals("game.cue", validCue.primaryFile?.displayName)

        val missingCue = RomDetector.validateDiscFiles(
            listOf(SelectedGameFile(cue.absolutePath, "game.cue", cue.length()))
        )
        assertTrue(missingCue.hasBlockingIssues)
        assertEquals(listOf("track01.bin"), missingCue.missingFiles)

        val badCue = File(dir, "evil.cue").apply { writeText("FILE \"../secret.bin\" BINARY\n") }
        val traversal = RomDetector.validateDiscFiles(
            listOf(SelectedGameFile(badCue.absolutePath, "evil.cue", badCue.length()))
        )
        assertTrue(traversal.hasBlockingIssues)
        assertEquals(listOf("../secret.bin"), traversal.unsafeReferences)

        val d1 = File(dir, "disc1.chd").apply { writeBytes(ByteArray(64)) }
        val d2 = File(dir, "disc2.chd").apply { writeBytes(ByteArray(64)) }
        val m3u = File(dir, "rpg.m3u").apply { writeText("# playlist\ndisc1.chd\ndisc2.chd\n") }
        val validM3u = RomDetector.validateDiscFiles(
            listOf(
                SelectedGameFile(d1.absolutePath, "disc1.chd", d1.length()),
                SelectedGameFile(d2.absolutePath, "disc2.chd", d2.length()),
                SelectedGameFile(m3u.absolutePath, "rpg.m3u", m3u.length()),
            )
        )
        assertFalse(validM3u.hasBlockingIssues)
        assertEquals(2, validM3u.referencedCount)
        assertEquals("rpg.m3u", validM3u.primaryFile?.displayName)

        val ccd = File(dir, "clone.ccd").apply { writeText("[CloneCD]\nVersion=3\n") }
        val img = File(dir, "clone.img").apply { writeBytes(ByteArray(128)) }
        val validCcd = RomDetector.validateDiscFiles(
            listOf(
                SelectedGameFile(ccd.absolutePath, "clone.ccd", ccd.length()),
                SelectedGameFile(img.absolutePath, "clone.img", img.length()),
            )
        )
        assertFalse(validCcd.hasBlockingIssues)
        assertEquals(listOf("clone.sub"), validCcd.optionalMissingFiles)
    }

    @Test
    fun verifiesThirteenArm32CoresAndDualAbiUniversalApk() {
        assertFalse(ConsoleSystem.supportsArm32("citra"))
        assertFalse(ConsoleSystem.supportsArm32("mame2016"))
        val arm32Specs = ConsoleSystem.allCoreSpecs.filter { ConsoleSystem.supportsArm32(it.coreId) }
        assertEquals(13, arm32Specs.size)

        val arm32Dir = File("build/apkadeCoreCache/armeabi-v7a")
        val arm64Dir = File("build/apkadeCoreCache/arm64-v8a")
        assertTrue("Expected armeabi-v7a cache dir", arm32Dir.isDirectory)

        for (core in arm32Specs) {
            val zip = File(arm32Dir, "${core.libraryName}.zip")
            assertTrue("Missing cached arm32 core zip: ${zip.name}", zip.isFile && zip.length() > 1024L)
            java.util.zip.ZipFile(zip).use { zf ->
                val soEntry = zf.entries().asSequence().firstOrNull { !it.isDirectory && it.name.endsWith(".so") }
                assertTrue("No .so inside arm32 ${zip.name}", soEntry != null)
                val hdr = ByteArray(20)
                val read = zf.getInputStream(soEntry!!).use { it.read(hdr) }
                assertEquals(20, read)
                assertEquals(0x7F.toByte(), hdr[0])
                assertEquals('E'.code.toByte(), hdr[1])
                assertEquals('L'.code.toByte(), hdr[2])
                assertEquals('F'.code.toByte(), hdr[3])
                assertEquals("Expected ELF32 in ${zip.name}", 1.toByte(), hdr[4])
                val machine = (hdr[18].toInt() and 0xFF) or ((hdr[19].toInt() and 0xFF) shl 8)
                assertEquals("Expected ARM (40) in ${zip.name}", 40, machine)
            }
        }

        val templateApk = File("../player/build/outputs/apk/debug/player-debug.apk")
        val debugKeystore = File("../debug.keystore")
        val core64 = tempFolder.newFile("fceumm_64.so")
        val core32 = tempFolder.newFile("fceumm_32.so")
        extractSoFromZip(File(arm64Dir, "libfceumm_libretro_android.so.zip"), core64)
        extractSoFromZip(File(arm32Dir, "libfceumm_libretro_android.so.zip"), core32)

        val pkg = "com.apkade.universal_demo"
        val aligned = tempFolder.newFile("universal_aligned.apk")
        val signed = tempFolder.newFile("universal_signed.apk")
        FileOutputStream(aligned).use { fos ->
            AlignedApkWriter(fos).use { writer ->
                java.util.zip.ZipInputStream(templateApk.inputStream().buffered(65_536)).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val name = entry.name
                        if (!entry.isDirectory && RomDetector.isSafeZipEntryName(name) && !AlignedApkWriter.isOldSignatureEntry(name)) {
                            when {
                                name == "AndroidManifest.xml" ->
                                    writer.writeDeflated(name, BinaryXmlPatcher.patchManifest(zis.readBytes(), pkg, "Universal", newVersionName = "1.5", newVersionCode = 7))
                                name == "resources.arsc" ->
                                    writer.writeStored(name, BinaryXmlPatcher.patchResourcesArscPackageName(zis.readBytes(), pkg), 4)
                                name.endsWith(".so") ->
                                    writer.writeStored(name, zis.readBytes(), AlignedApkWriter.ALIGN_SO)
                                entry.method == ZipEntry.STORED ->
                                    writer.writeStored(name, zis.readBytes(), 4)
                                else ->
                                    writer.writeDeflated(name, zis.readBytes())
                            }
                        }
                        entry = zis.nextEntry
                    }
                }
                writer.writeDeflated("assets/apkade/config.json", """{"schemaVersion":3,"title":"Universal","packageId":"$pkg"}""".toByteArray())
                writer.writeStoredFromFile("lib/arm64-v8a/libfceumm_libretro_android.so", core64, AlignedApkWriter.ALIGN_SO)
                writer.writeStoredFromFile("lib/armeabi-v7a/libfceumm_libretro_android.so", core32, AlignedApkWriter.ALIGN_SO)
            }
        }

        val ks = java.security.KeyStore.getInstance("JKS").apply {
            debugKeystore.inputStream().use { load(it, "android".toCharArray()) }
        }
        val key = ks.getKey("androiddebugkey", "android".toCharArray()) as java.security.PrivateKey
        val cert = ks.getCertificate("androiddebugkey") as java.security.cert.X509Certificate
        val signerConfig = com.android.apksig.ApkSigner.SignerConfig.Builder("APKADE", key, listOf(cert)).build()
        com.android.apksig.ApkSigner.Builder(listOf(signerConfig))
            .setMinSdkVersion(24)
            .setV1SigningEnabled(true)
            .setV2SigningEnabled(true)
            .setV3SigningEnabled(true)
            .setInputApk(aligned)
            .setOutputApk(signed)
            .build()
            .sign()

        val v = com.android.apksig.ApkVerifier.Builder(signed)
            .setMinCheckedPlatformVersion(24)
            .setMaxCheckedPlatformVersion(36)
            .build()
            .verify()
        assertTrue("Universal APK verify failed: ${v.allErrors}", v.isVerified && v.allErrors.isEmpty())

        val sdkRoot = System.getenv("ANDROID_SDK_ROOT") ?: System.getenv("ANDROID_HOME")
        val buildTools = sdkRoot?.let { File(it, "build-tools").listFiles()?.filter(File::isDirectory)?.maxByOrNull(File::getName) }
        if (buildTools != null) {
            val zipalign = File(buildTools, "zipalign")
            if (zipalign.canExecute()) {
                val (zc, zo) = runTool(zipalign.absolutePath, "-c", "-P", "16", "4", signed.absolutePath)
                assertEquals("Universal zipalign failed: $zo", 0, zc)
            }
            val aapt2 = File(buildTools, "aapt2")
            if (aapt2.canExecute()) {
                val (ac, ao) = runTool(aapt2.absolutePath, "dump", "badging", signed.absolutePath)
                assertEquals("Universal aapt2 failed: $ao", 0, ac)
                assertTrue("Expected arm64-v8a in badging: $ao", ao.contains("arm64-v8a"))
                assertTrue("Expected armeabi-v7a in badging: $ao", ao.contains("armeabi-v7a"))
                assertTrue("Expected versionCode='7': $ao", ao.contains("versionCode='7'"))
                assertTrue("Expected versionName='1.5': $ao", ao.contains("versionName='1.5'"))
            }
            val apksigner = File(buildTools, "apksigner")
            if (apksigner.canExecute()) {
                val (sc, so) = runTool(apksigner.absolutePath, "verify", "--min-sdk-version", "24", signed.absolutePath)
                assertEquals("Universal apksigner failed: $so", 0, sc)
            }
        }
    }

    private fun extractSoFromZip(zipFile: File, dest: File) {
        java.util.zip.ZipFile(zipFile).use { zf ->
            val soEntry = zf.entries().asSequence().first { !it.isDirectory && it.name.endsWith(".so") }
            zf.getInputStream(soEntry).buffered(65_536).use { input ->
                FileOutputStream(dest).use { out -> input.copyTo(out, 65_536) }
            }
        }
    }

    private fun packageAndSignSample(
        templateApk: File,
        debugKeystore: File,
        pkg: String,
        label: String,
        coreLibName: String,
        coreFile: File,
        deflateCore: Boolean,
        romEntryName: String,
        romFile: File,
        extraStoredFiles: Map<String, File>,
    ): File {
        val aligned = tempFolder.newFile("${pkg}_aligned.apk")
        val signed = tempFolder.newFile("${pkg}_signed.apk")
        FileOutputStream(aligned).use { fos ->
            AlignedApkWriter(fos).use { writer ->
                java.util.zip.ZipInputStream(templateApk.inputStream().buffered(65_536)).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val name = entry.name
                        if (!entry.isDirectory &&
                            RomDetector.isSafeZipEntryName(name) &&
                            !AlignedApkWriter.isOldSignatureEntry(name) &&
                            !(name.startsWith("lib/") && !name.startsWith("lib/arm64-v8a/"))
                        ) {
                            when {
                                name == "AndroidManifest.xml" ->
                                    writer.writeDeflated(name, BinaryXmlPatcher.patchManifest(zis.readBytes(), pkg, label))
                                name == "resources.arsc" ->
                                    writer.writeStored(name, BinaryXmlPatcher.patchResourcesArscPackageName(zis.readBytes(), pkg), 4)
                                name.endsWith(".so") ->
                                    writer.writeStored(name, zis.readBytes(), AlignedApkWriter.ALIGN_SO)
                                entry.method == ZipEntry.STORED ->
                                    writer.writeStored(name, zis.readBytes(), 4)
                                else ->
                                    writer.writeDeflated(name, zis.readBytes())
                            }
                        }
                        entry = zis.nextEntry
                    }
                }
                writer.writeDeflated("assets/apkade/config.json", """{"schemaVersion":2,"title":"$label","packageId":"$pkg"}""".toByteArray())
                writer.writeStoredFromFile(romEntryName, romFile, 4)
                extraStoredFiles.forEach { (entryPath, f) -> writer.writeStoredFromFile(entryPath, f, 4) }
                if (deflateCore) {
                    coreFile.inputStream().buffered(65_536).use { writer.writeDeflatedStream("lib/arm64-v8a/$coreLibName", it) }
                } else {
                    writer.writeStoredFromFile("lib/arm64-v8a/$coreLibName", coreFile, AlignedApkWriter.ALIGN_SO)
                }
            }
        }
        val ks = java.security.KeyStore.getInstance("JKS").apply {
            debugKeystore.inputStream().use { load(it, "android".toCharArray()) }
        }
        val key = ks.getKey("androiddebugkey", "android".toCharArray()) as java.security.PrivateKey
        val cert = ks.getCertificate("androiddebugkey") as java.security.cert.X509Certificate
        val signerConfig = com.android.apksig.ApkSigner.SignerConfig.Builder("APKADE", key, listOf(cert)).build()
        com.android.apksig.ApkSigner.Builder(listOf(signerConfig))
            .setMinSdkVersion(24)
            .setV1SigningEnabled(true)
            .setV2SigningEnabled(true)
            .setV3SigningEnabled(true)
            .setInputApk(aligned)
            .setOutputApk(signed)
            .build()
            .sign()
        val v = com.android.apksig.ApkVerifier.Builder(signed)
            .setMinCheckedPlatformVersion(24)
            .setMaxCheckedPlatformVersion(36)
            .build()
            .verify()
        assertTrue("Verification failed for $pkg: ${v.allErrors}", v.isVerified && v.allErrors.isEmpty())

        val sdkRoot = System.getenv("ANDROID_SDK_ROOT") ?: System.getenv("ANDROID_HOME")
        val buildTools = sdkRoot?.let { File(it, "build-tools").listFiles()?.filter(File::isDirectory)?.maxByOrNull(File::getName) }
        if (buildTools != null) {
            val zipalign = File(buildTools, "zipalign")
            if (zipalign.canExecute()) {
                val (zc, zo) = runTool(zipalign.absolutePath, "-c", "-P", "16", "4", signed.absolutePath)
                assertEquals("zipalign failed for $pkg: $zo", 0, zc)
            }
            val aapt2 = File(buildTools, "aapt2")
            if (aapt2.canExecute()) {
                val (ac, ao) = runTool(aapt2.absolutePath, "dump", "badging", signed.absolutePath)
                assertEquals("aapt2 failed for $pkg: $ao", 0, ac)
                assertTrue("aapt2 missing pkg $pkg", ao.contains("name='$pkg'"))
            }
            val apksigner = File(buildTools, "apksigner")
            if (apksigner.canExecute()) {
                val (sc, so) = runTool(apksigner.absolutePath, "verify", "--min-sdk-version", "24", signed.absolutePath)
                assertEquals("apksigner failed for $pkg: $so", 0, sc)
            }
        }
        return signed
    }

    private fun runTool(vararg cmd: String): Pair<Int, String> {
        val proc = ProcessBuilder(*cmd).redirectErrorStream(true).start()
        val output = proc.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
        return proc.waitFor() to output
    }

    @Test
    fun allFiveStringsXmlFilesHaveMatchingKeysAndValidAppName() {
        val dirs = listOf("values", "values-ar", "values-fr", "values-es", "values-tr")
        val factory = javax.xml.parsers.DocumentBuilderFactory.newInstance()
        var baselineKeys: Set<String>? = null
        for (dir in dirs) {
            val file = File("src/main/res/$dir/strings.xml")
            assertTrue("Missing ${file.path}", file.isFile)
            val doc = factory.newDocumentBuilder().parse(file)
            val nodes = doc.getElementsByTagName("string")
            val entries = LinkedHashMap<String, String>()
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as org.w3c.dom.Element
                val name = el.getAttribute("name")
                val value = el.textContent ?: ""
                assertFalse("Duplicate key '$name' in $dir", entries.containsKey(name))
                assertTrue("Blank string '$name' in $dir", value.isNotBlank())
                entries[name] = value
            }
            assertEquals("app_name must be APKade in $dir", "APKade", entries["app_name"])
            if (baselineKeys == null) {
                baselineKeys = entries.keys
                assertTrue("Expected at least 350 localized strings", entries.size >= 350)
            } else {
                val missing = baselineKeys - entries.keys
                val extra = entries.keys - baselineKeys
                assertTrue("Missing keys in $dir: $missing", missing.isEmpty())
                assertTrue("Extra keys in $dir: $extra", extra.isEmpty())
            }
        }
    }

    private fun buildSyntheticAxml(strings: List<String>, utf8: Boolean): ByteArray {
        val dataOut = ByteArrayOutputStream()
        val offsets = IntArray(strings.size)
        for ((i, s) in strings.withIndex()) {
            offsets[i] = dataOut.size()
            if (utf8) {
                val utf8Bytes = s.toByteArray(StandardCharsets.UTF_8)
                dataOut.write(s.length)
                dataOut.write(utf8Bytes.size)
                dataOut.write(utf8Bytes)
                dataOut.write(0)
            } else {
                dataOut.write(s.length and 0xFF)
                dataOut.write((s.length shr 8) and 0xFF)
                dataOut.write(s.toByteArray(StandardCharsets.UTF_16LE))
                dataOut.write(0)
                dataOut.write(0)
            }
        }
        while (dataOut.size() % 4 != 0) dataOut.write(0)
        val encoded = dataOut.toByteArray()
        val stringsStart = 28 + strings.size * 4
        val spSize = stringsStart + encoded.size
        val tail = ByteArray(12) { 0x5A }
        val total = 8 + spSize + tail.size

        val bb = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN)
        bb.putShort(0x0003); bb.putShort(8); bb.putInt(total)
        bb.putShort(0x0001); bb.putShort(28); bb.putInt(spSize)
        bb.putInt(strings.size); bb.putInt(0)
        bb.putInt(if (utf8) (1 shl 8) or 1 else 1)
        bb.putInt(stringsStart); bb.putInt(0)
        offsets.forEach { bb.putInt(it) }
        bb.put(encoded)
        bb.put(tail)
        return bb.array()
    }

    private fun findStoredDataOffsets(file: File): Map<String, Long> =
        findStoredDataOffsets(file.readBytes())

    private fun findStoredDataOffsets(zipBytes: ByteArray): Map<String, Long> {
        val buf = ByteBuffer.wrap(zipBytes).order(ByteOrder.LITTLE_ENDIAN)
        // Locate End of Central Directory (0x06054B50) scanning backwards from the end of the file
        var eocd = -1
        val minEocd = maxOf(0, zipBytes.size - 65_557)
        for (i in zipBytes.size - 22 downTo minEocd) {
            if (buf.getInt(i) == 0x06054B50) {
                eocd = i
                break
            }
        }
        require(eocd >= 0) { "Missing ZIP EOCD" }
        val entryCount = buf.getShort(eocd + 10).toInt() and 0xFFFF
        val cdOffset = buf.getInt(eocd + 16)
        val result = mutableMapOf<String, Long>()
        var pos = cdOffset
        repeat(entryCount) {
            require(buf.getInt(pos) == 0x02014B50) { "Invalid central directory header at $pos" }
            val method = buf.getShort(pos + 10).toInt() and 0xFFFF
            val nameLen = buf.getShort(pos + 28).toInt() and 0xFFFF
            val extraLen = buf.getShort(pos + 30).toInt() and 0xFFFF
            val commentLen = buf.getShort(pos + 32).toInt() and 0xFFFF
            val localOffset = buf.getInt(pos + 42)
            val name = String(zipBytes, pos + 46, nameLen, StandardCharsets.UTF_8)
            if (method == ZipEntry.STORED) {
                val lhNameLen = buf.getShort(localOffset + 26).toInt() and 0xFFFF
                val lhExtraLen = buf.getShort(localOffset + 28).toInt() and 0xFFFF
                result[name] = (localOffset + 30 + lhNameLen + lhExtraLen).toLong()
            }
            pos += 46 + nameLen + extraLen + commentLen
        }
        return result
    }
}
