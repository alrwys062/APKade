package com.example.domain.model

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.ConsoleGrad3ds
import com.example.ui.theme.ConsoleGradArcade
import com.example.ui.theme.ConsoleGradAtari
import com.example.ui.theme.ConsoleGradDs
import com.example.ui.theme.ConsoleGradGb
import com.example.ui.theme.ConsoleGradGba
import com.example.ui.theme.ConsoleGradN64
import com.example.ui.theme.ConsoleGradNes
import com.example.ui.theme.ConsoleGradPs1
import com.example.ui.theme.ConsoleGradPsp
import com.example.ui.theme.ConsoleGradSega
import com.example.ui.theme.ConsoleGradSnes
import java.util.Locale

enum class CoreAvailability {
    READY,
    CORE_NOT_BUNDLED,
    COMING_SOON,
}

data class CoreSpec(
    val coreId: String,
    val coreName: String,
    val libraryName: String,
    val license: String,
    val sourceUrl: String,
)

data class BiosSlotSpec(
    val fileName: String,
    val label: String,
)

enum class ConsoleSystem(
    val id: String,
    val shortName: String,
    val displayName: String,
    val extensions: List<String>,
    val coreId: String,
    val coreName: String,
    val coreLibraryName: String?,
    val coreLicense: String,
    val coreSourceUrl: String,
    val phase: Int,
    val nativeAspectRatio: Float,
    val hasShoulderButtons: Boolean,
    val hasFourFaceButtons: Boolean,
    val hasTriggersL2R2: Boolean,
    val usesAnalogPrimary: Boolean,
    val usesTouchScreen: Boolean,
    val supportsOptionalBios: Boolean,
    val expectedBiosHint: String,
    val systemAssetZip: String?,
    val extraCores: List<CoreSpec>,
    val gradientColors: List<Color>,
    val gradientTopArgb: Int,
    val gradientBottomArgb: Int,
) {
    GBA(
        id = "gba",
        shortName = "GBA",
        displayName = "Game Boy Advance",
        extensions = listOf("gba", "agb"),
        coreId = "mgba",
        coreName = "mGBA",
        coreLibraryName = "libmgba_libretro_android.so",
        coreLicense = "MPL-2.0",
        coreSourceUrl = "https://github.com/libretro/mgba",
        phase = 2,
        nativeAspectRatio = 3f / 2f,
        hasShoulderButtons = true,
        hasFourFaceButtons = false,
        hasTriggersL2R2 = false,
        usesAnalogPrimary = false,
        usesTouchScreen = false,
        supportsOptionalBios = true,
        expectedBiosHint = "gba_bios.bin",
        systemAssetZip = null,
        extraCores = emptyList(),
        gradientColors = ConsoleGradGba,
        gradientTopArgb = 0xFF7C4DFF.toInt(),
        gradientBottomArgb = 0xFF261C58.toInt(),
    ),
    NES(
        id = "nes",
        shortName = "NES",
        displayName = "Nintendo Entertainment System",
        extensions = listOf("nes", "unf", "unif", "fds"),
        coreId = "fceumm",
        coreName = "FCEUmm",
        coreLibraryName = "libfceumm_libretro_android.so",
        coreLicense = "GPL-2.0-or-later",
        coreSourceUrl = "https://github.com/libretro/libretro-fceumm",
        phase = 2,
        nativeAspectRatio = 4f / 3f,
        hasShoulderButtons = false,
        hasFourFaceButtons = false,
        hasTriggersL2R2 = false,
        usesAnalogPrimary = false,
        usesTouchScreen = false,
        supportsOptionalBios = true,
        expectedBiosHint = "disksys.rom",
        systemAssetZip = null,
        extraCores = emptyList(),
        gradientColors = ConsoleGradNes,
        gradientTopArgb = 0xFF3CA365.toInt(),
        gradientBottomArgb = 0xFF153425.toInt(),
    ),
    GB_GBC(
        id = "gb_gbc",
        shortName = "GB/GBC",
        displayName = "Game Boy / Color",
        extensions = listOf("gb", "gbc", "dmg", "sgb"),
        coreId = "gambatte",
        coreName = "Gambatte",
        coreLibraryName = "libgambatte_libretro_android.so",
        coreLicense = "GPL-2.0-only",
        coreSourceUrl = "https://github.com/libretro/gambatte-libretro",
        phase = 2,
        nativeAspectRatio = 10f / 9f,
        hasShoulderButtons = false,
        hasFourFaceButtons = false,
        hasTriggersL2R2 = false,
        usesAnalogPrimary = false,
        usesTouchScreen = false,
        supportsOptionalBios = false,
        expectedBiosHint = "",
        systemAssetZip = null,
        extraCores = emptyList(),
        gradientColors = ConsoleGradGb,
        gradientTopArgb = 0xFF7BC943.toInt(),
        gradientBottomArgb = 0xFF1C3B22.toInt(),
    ),
    SNES(
        id = "snes",
        shortName = "SNES",
        displayName = "Super Nintendo",
        extensions = listOf("sfc", "smc", "fig", "swc"),
        coreId = "bsnes",
        coreName = "bsnes",
        coreLibraryName = "libbsnes_libretro_android.so",
        coreLicense = "GPL-3.0-only",
        coreSourceUrl = "https://github.com/libretro/bsnes-libretro",
        phase = 3,
        nativeAspectRatio = 4f / 3f,
        hasShoulderButtons = true,
        hasFourFaceButtons = true,
        hasTriggersL2R2 = false,
        usesAnalogPrimary = false,
        usesTouchScreen = false,
        supportsOptionalBios = false,
        expectedBiosHint = "",
        systemAssetZip = null,
        extraCores = emptyList(),
        gradientColors = ConsoleGradSnes,
        gradientTopArgb = 0xFF00C2D1.toInt(),
        gradientBottomArgb = 0xFF0E3447.toInt(),
    ),
    SEGA(
        id = "sega",
        shortName = "SEGA",
        displayName = "Sega (MD / MS / GG)",
        extensions = listOf("md", "gen", "smd", "sms", "gg", "sg"),
        coreId = "blastem",
        coreName = "BlastEm",
        coreLibraryName = "libblastem_libretro_android.so",
        coreLicense = "GPL-3.0-or-later",
        coreSourceUrl = "https://github.com/libretro/blastem",
        phase = 3,
        nativeAspectRatio = 4f / 3f,
        hasShoulderButtons = false,
        hasFourFaceButtons = true,
        hasTriggersL2R2 = false,
        usesAnalogPrimary = false,
        usesTouchScreen = false,
        supportsOptionalBios = false,
        expectedBiosHint = "",
        systemAssetZip = null,
        extraCores = listOf(
            CoreSpec(
                coreId = "gearsystem",
                coreName = "Gearsystem",
                libraryName = "libgearsystem_libretro_android.so",
                license = "GPL-3.0-only",
                sourceUrl = "https://github.com/drhelius/Gearsystem",
            ),
        ),
        gradientColors = ConsoleGradSega,
        gradientTopArgb = 0xFF2962FF.toInt(),
        gradientBottomArgb = 0xFF11214F.toInt(),
    ),
    ATARI(
        id = "atari",
        shortName = "ATARI",
        displayName = "Atari (2600 / 7800 / Lynx)",
        extensions = listOf("a26", "a78", "lnx"),
        coreId = "stella",
        coreName = "Stella",
        coreLibraryName = "libstella_libretro_android.so",
        coreLicense = "GPL-2.0-or-later",
        coreSourceUrl = "https://github.com/libretro/stella-libretro",
        phase = 3,
        nativeAspectRatio = 4f / 3f,
        hasShoulderButtons = false,
        hasFourFaceButtons = false,
        hasTriggersL2R2 = false,
        usesAnalogPrimary = false,
        usesTouchScreen = false,
        supportsOptionalBios = true,
        expectedBiosHint = "lynxboot.img",
        systemAssetZip = null,
        extraCores = listOf(
            CoreSpec(
                coreId = "prosystem",
                coreName = "ProSystem",
                libraryName = "libprosystem_libretro_android.so",
                license = "GPL-2.0-only",
                sourceUrl = "https://github.com/libretro/prosystem-libretro",
            ),
            CoreSpec(
                coreId = "handy",
                coreName = "Handy",
                libraryName = "libhandy_libretro_android.so",
                license = "Zlib",
                sourceUrl = "https://github.com/libretro/libretro-handy",
            ),
        ),
        gradientColors = ConsoleGradAtari,
        gradientTopArgb = 0xFFFF7A2F.toInt(),
        gradientBottomArgb = 0xFF421F0E.toInt(),
    ),
    N64(
        id = "n64",
        shortName = "N64",
        displayName = "Nintendo 64",
        extensions = listOf("n64", "z64", "v64", "ndd"),
        coreId = "mupen64plus_next_gles3",
        coreName = "Mupen64Plus-Next",
        coreLibraryName = "libmupen64plus_next_gles3_libretro_android.so",
        coreLicense = "GPL-2.0-or-later",
        coreSourceUrl = "https://github.com/libretro/mupen64plus-libretro-nx",
        phase = 3,
        nativeAspectRatio = 4f / 3f,
        hasShoulderButtons = true,
        hasFourFaceButtons = true,
        hasTriggersL2R2 = true,
        usesAnalogPrimary = true,
        usesTouchScreen = false,
        supportsOptionalBios = false,
        expectedBiosHint = "",
        systemAssetZip = null,
        extraCores = emptyList(),
        gradientColors = ConsoleGradN64,
        gradientTopArgb = 0xFFE5484D.toInt(),
        gradientBottomArgb = 0xFF3D161C.toInt(),
    ),
    PS1(
        id = "ps1",
        shortName = "PS1",
        displayName = "PlayStation",
        extensions = listOf("cue", "chd", "m3u", "iso", "pbp", "bin", "img", "mdf", "toc", "cbn", "ccd", "psf", "exe"),
        coreId = "pcsx_rearmed",
        coreName = "PCSX ReARMed",
        coreLibraryName = "libpcsx_rearmed_libretro_android.so",
        coreLicense = "GPL-2.0-or-later",
        coreSourceUrl = "https://github.com/libretro/pcsx_rearmed",
        phase = 3,
        nativeAspectRatio = 4f / 3f,
        hasShoulderButtons = true,
        hasFourFaceButtons = true,
        hasTriggersL2R2 = true,
        usesAnalogPrimary = true,
        usesTouchScreen = false,
        supportsOptionalBios = true,
        expectedBiosHint = "scph5501.bin / scph5500.bin / scph5502.bin",
        systemAssetZip = null,
        extraCores = emptyList(),
        gradientColors = ConsoleGradPs1,
        gradientTopArgb = 0xFFBE356F.toInt(),
        gradientBottomArgb = 0xFF3A162D.toInt(),
    ),
    PSP(
        id = "psp",
        shortName = "PSP",
        displayName = "PlayStation Portable",
        extensions = listOf("cso", "zso", "iso", "elf", "prx"),
        coreId = "ppsspp",
        coreName = "PPSSPP",
        coreLibraryName = "libppsspp_libretro_android.so",
        coreLicense = "GPL-2.0-or-later",
        coreSourceUrl = "https://github.com/hrydgard/ppsspp",
        phase = 3,
        nativeAspectRatio = 16f / 9f,
        hasShoulderButtons = true,
        hasFourFaceButtons = true,
        hasTriggersL2R2 = false,
        usesAnalogPrimary = true,
        usesTouchScreen = false,
        supportsOptionalBios = false,
        expectedBiosHint = "",
        systemAssetZip = "PPSSPP.zip",
        extraCores = emptyList(),
        gradientColors = ConsoleGradPsp,
        gradientTopArgb = 0xFF5C7CFA.toInt(),
        gradientBottomArgb = 0xFF1B234A.toInt(),
    ),
    ARCADE(
        id = "arcade",
        shortName = "ARCADE",
        displayName = "Arcade",
        extensions = listOf("rom", "mame"),
        coreId = "mame2016",
        coreName = "MAME 2016",
        coreLibraryName = "libmame2016_libretro_android.so",
        coreLicense = "GPL-2.0-or-later",
        coreSourceUrl = "https://github.com/libretro/mame2016-libretro",
        phase = 3,
        nativeAspectRatio = 4f / 3f,
        hasShoulderButtons = true,
        hasFourFaceButtons = true,
        hasTriggersL2R2 = false,
        usesAnalogPrimary = false,
        usesTouchScreen = false,
        supportsOptionalBios = false,
        expectedBiosHint = "",
        systemAssetZip = null,
        extraCores = emptyList(),
        gradientColors = ConsoleGradArcade,
        gradientTopArgb = 0xFFFFB830.toInt(),
        gradientBottomArgb = 0xFF422C0A.toInt(),
    ),
    DS(
        id = "ds",
        shortName = "DS",
        displayName = "Nintendo DS",
        extensions = listOf("nds", "ids"),
        coreId = "melondsds",
        coreName = "melonDS DS",
        coreLibraryName = "libmelondsds_libretro_android.so",
        coreLicense = "GPL-3.0-or-later",
        coreSourceUrl = "https://github.com/JesseTG/melonds-ds",
        phase = 3,
        nativeAspectRatio = 2f / 3f,
        hasShoulderButtons = true,
        hasFourFaceButtons = true,
        hasTriggersL2R2 = false,
        usesAnalogPrimary = false,
        usesTouchScreen = true,
        supportsOptionalBios = true,
        expectedBiosHint = "bios7.bin / bios9.bin / firmware.bin",
        systemAssetZip = null,
        extraCores = emptyList(),
        gradientColors = ConsoleGradDs,
        gradientTopArgb = 0xFF00B4D8.toInt(),
        gradientBottomArgb = 0xFF0E2F42.toInt(),
    ),
    N3DS(
        id = "3ds",
        shortName = "3DS",
        displayName = "Nintendo 3DS",
        extensions = listOf("3ds", "cci", "cxi", "app"),
        coreId = "citra",
        coreName = "Citra",
        coreLibraryName = "libcitra_libretro_android.so",
        coreLicense = "GPL-2.0-or-later",
        coreSourceUrl = "https://github.com/libretro/citra",
        phase = 3,
        nativeAspectRatio = 5f / 6f,
        hasShoulderButtons = true,
        hasFourFaceButtons = true,
        hasTriggersL2R2 = true,
        usesAnalogPrimary = true,
        usesTouchScreen = true,
        supportsOptionalBios = false,
        expectedBiosHint = "",
        systemAssetZip = null,
        extraCores = emptyList(),
        gradientColors = ConsoleGrad3ds,
        gradientTopArgb = 0xFFF04E8A.toInt(),
        gradientBottomArgb = 0xFF3F162A.toInt(),
    );

    val isSupportedTarget: Boolean get() = coreLibraryName != null

    val supportsDualAnalog: Boolean get() = this == PS1 || this == N3DS

    val biosSlots: List<BiosSlotSpec>
        get() = when (this) {
            PS1 -> listOf(
                BiosSlotSpec("scph5501.bin", "BIOS USA (scph5501)"),
                BiosSlotSpec("scph5500.bin", "BIOS Japan (scph5500)"),
                BiosSlotSpec("scph5502.bin", "BIOS Europe (scph5502)"),
            )
            DS -> listOf(
                BiosSlotSpec("bios7.bin", "DS ARM7 (bios7.bin)"),
                BiosSlotSpec("bios9.bin", "DS ARM9 (bios9.bin)"),
                BiosSlotSpec("firmware.bin", "DS Firmware (firmware.bin)"),
            )
            GBA -> listOf(BiosSlotSpec("gba_bios.bin", "GBA BIOS (gba_bios.bin)"))
            NES -> listOf(BiosSlotSpec("disksys.rom", "FDS BIOS (disksys.rom)"))
            ATARI -> listOf(BiosSlotSpec("lynxboot.img", "Atari Lynx (lynxboot.img)"))
            else -> emptyList()
        }

    val primaryCore: CoreSpec?
        get() = coreLibraryName?.let {
            CoreSpec(coreId, coreName, it, coreLicense, coreSourceUrl)
        }

    val allCores: List<CoreSpec>
        get() = listOfNotNull(primaryCore) + extraCores

    fun resolveCoreForRom(effectiveRomName: String, detailNote: String = ""): CoreSpec {
        val ext = effectiveRomName.substringAfterLast('.', "").lowercase(Locale.US)
        val note = detailNote.lowercase(Locale.US)
        val matched = when (this) {
            SEGA -> if (ext in setOf("sms", "gg", "sg") || "master system" in note || "game gear" in note) {
                extraCores.firstOrNull { it.coreId == "gearsystem" }
            } else null
            ATARI -> when {
                ext == "a78" || "7800" in note -> extraCores.firstOrNull { it.coreId == "prosystem" }
                ext == "lnx" || "lynx" in note -> extraCores.firstOrNull { it.coreId == "handy" }
                else -> null
            }
            else -> null
        }
        return matched ?: requireNotNull(primaryCore) { "No core configured for $displayName" }
    }

    companion object {
        val supportedSystems: List<ConsoleSystem> get() = entries.filter { it.isSupportedTarget }
        val allCoreSpecs: List<CoreSpec> get() = entries.flatMap { it.allCores }
        val orderedShowcase: List<ConsoleSystem>
            get() = listOf(PS1, PSP, GB_GBC, GBA, NES, SNES, SEGA, N64, DS, N3DS, ATARI, ARCADE)

        fun supportsInternalResolution(coreId: String): Boolean =
            coreId in setOf("pcsx_rearmed", "ppsspp", "mupen64plus_next_gles3", "melondsds", "citra")

        fun coreResolutionCaption(coreId: String, scale: Int): String {
            val s = scale.coerceIn(1, 4)
            return when (coreId) {
                "pcsx_rearmed" -> if (s >= 2) "NEON enabled (2x)" else "disabled"
                "ppsspp" -> "${480 * s}x${272 * s}"
                "mupen64plus_next_gles3" -> when (s) {
                    1 -> "320x240"
                    2 -> "640x480"
                    3 -> "960x720"
                    else -> "1280x960"
                }
                "melondsds" -> "${s}x (${256 * s}x${384 * s})"
                "citra" -> if (s == 1) "1x (Native)" else "${s}x"
                else -> "${s}x"
            }
        }

        fun supportsArm32(coreId: String): Boolean =
            coreId !in setOf("citra", "mame2016")

        fun fromId(id: String): ConsoleSystem =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: GBA
    }
}

data class LibraryLicenseEntry(
    val name: String,
    val license: String,
    val url: String,
    val role: String,
)

data class ExcludedCoreEntry(
    val name: String,
    val system: String,
    val reason: String,
    val replacement: String,
)

object OpenSourceNotices {
    val libraries = listOf(
        LibraryLicenseEntry(
            name = "LibretroDroid",
            license = "GPL-3.0",
            url = "https://github.com/Swordfish90/LibretroDroid",
            role = "Android libretro frontend embedded in the standalone player template",
        ),
        LibraryLicenseEntry(
            name = "PPSSPP Core Assets",
            license = "GPL-2.0-or-later",
            url = "https://github.com/hrydgard/ppsspp/tree/master/assets",
            role = "Open-source UI fonts, atlas, and shaders for PSP (no console BIOS)",
        ),
        LibraryLicenseEntry(
            name = "Gearsystem",
            license = "GPL-3.0-only",
            url = "https://github.com/drhelius/Gearsystem",
            role = "Companion core for Sega Master System, Game Gear, and SG-1000",
        ),
        LibraryLicenseEntry(
            name = "ProSystem",
            license = "GPL-2.0-only",
            url = "https://github.com/libretro/prosystem-libretro",
            role = "Companion core for Atari 7800",
        ),
        LibraryLicenseEntry(
            name = "Handy",
            license = "Zlib",
            url = "https://github.com/libretro/libretro-handy",
            role = "Companion core for Atari Lynx",
        ),
        LibraryLicenseEntry(
            name = "Android apksig",
            license = "Apache-2.0",
            url = "https://android.googlesource.com/platform/tools/apksig",
            role = "On-device APK Signature Scheme v1/v2/v3 signing",
        ),
        LibraryLicenseEntry(
            name = "AndroidX, Jetpack Compose & Room",
            license = "Apache-2.0",
            url = "https://developer.android.com/jetpack",
            role = "UI toolkit, navigation, and local database",
        ),
        LibraryLicenseEntry(
            name = "Coil",
            license = "Apache-2.0",
            url = "https://github.com/coil-kt/coil",
            role = "Image loading for custom game icons",
        ),
        LibraryLicenseEntry(
            name = "Cairo Font",
            license = "SIL OFL-1.1",
            url = "https://fonts.google.com/specimen/Cairo",
            role = "Arabic & Latin bundled typography",
        ),
    )

    val excludedCores = listOf(
        ExcludedCoreEntry("Snes9x", "SNES", "Non-commercial clause", "bsnes (GPL-3.0)"),
        ExcludedCoreEntry("Genesis Plus GX", "Sega", "Non-commercial license", "BlastEm & Gearsystem (GPL-3.0)"),
        ExcludedCoreEntry("PicoDrive", "Sega", "Non-commercial license", "BlastEm & Gearsystem (GPL-3.0)"),
        ExcludedCoreEntry("FinalBurn Neo", "Arcade", "Non-commercial license", "MAME 2016 (GPL-2.0+)"),
        ExcludedCoreEntry("MAME 2003-Plus", "Arcade", "Non-commercial MAME 0.78 license", "MAME 2016 (GPL-2.0+)"),
    )
}
