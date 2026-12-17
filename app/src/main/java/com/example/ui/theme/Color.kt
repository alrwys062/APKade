package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Core brand palette matching the APKade style guide
val ApkadeBgDark = Color(0xFF0B0D17)
val ApkadeNavDark = Color(0xFF0F1220)
val ApkadeCardDark = Color(0xFF161A2B)
val ApkadeCardElevatedDark = Color(0xFF1D2238)
val ApkadeOutlineDark = Color(0xFF282E48)
val ApkadeOutlineSubtleDark = Color(0xFF1F253B)

val ApkadeViolet = Color(0xFF7C4DFF)
val ApkadeCyan = Color(0xFF00E5FF)
val ApkadeMidBlue = Color(0xFF3399FF)

val ApkadeTextPrimaryDark = Color(0xFFF6F8FF)
val ApkadeTextSecondaryDark = Color(0xFF8E98B5)
val ApkadeTextMutedDark = Color(0xFF66708E)

val ApkadeSuccess = Color(0xFF2CE5A7)
val ApkadeWarning = Color(0xFFFFB74D)
val ApkadeError = Color(0xFFFF5C7A)

// Crisp light-mode counterpart (optional toggle; dark is default)
val ApkadeBgLight = Color(0xFFF4F6FC)
val ApkadeNavLight = Color(0xFFFFFFFF)
val ApkadeCardLight = Color(0xFFFFFFFF)
val ApkadeCardElevatedLight = Color(0xFFEBEEF8)
val ApkadeOutlineLight = Color(0xFFD6DCEB)
val ApkadeTextPrimaryLight = Color(0xFF111526)
val ApkadeTextSecondaryLight = Color(0xFF4F5A78)

// Signature vibrant console gradient pairs (top -> bottom)
val ConsoleGradGba = listOf(Color(0xFF7C4DFF), Color(0xFF261C58))
val ConsoleGradSnes = listOf(Color(0xFF00C2D1), Color(0xFF0E3447))
val ConsoleGradNes = listOf(Color(0xFF3CA365), Color(0xFF153425))
val ConsoleGradPs1 = listOf(Color(0xFFBE356F), Color(0xFF3A162D))
val ConsoleGradGb = listOf(Color(0xFF7BC943), Color(0xFF1C3B22))
val ConsoleGradSega = listOf(Color(0xFF2962FF), Color(0xFF11214F))
val ConsoleGradAtari = listOf(Color(0xFFFF7A2F), Color(0xFF421F0E))
val ConsoleGradN64 = listOf(Color(0xFFE5484D), Color(0xFF3D161C))
val ConsoleGradPsp = listOf(Color(0xFF5C7CFA), Color(0xFF1B234A))
val ConsoleGradArcade = listOf(Color(0xFFFFB830), Color(0xFF422C0A))
val ConsoleGradDs = listOf(Color(0xFF00B4D8), Color(0xFF0E2F42))
val ConsoleGrad3ds = listOf(Color(0xFFF04E8A), Color(0xFF3F162A))

object ApkadeGradients {
    val primaryHorizontal: Brush
        get() = Brush.horizontalGradient(listOf(ApkadeViolet, ApkadeMidBlue, ApkadeCyan))

    val primaryDiagonal: Brush
        get() = Brush.linearGradient(listOf(ApkadeViolet, ApkadeCyan))

    val primarySubtle: Brush
        get() = Brush.horizontalGradient(
            listOf(ApkadeViolet.copy(alpha = 0.22f), ApkadeCyan.copy(alpha = 0.22f))
        )
}
