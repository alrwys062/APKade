package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.apk.IconBitmapGenerator
import com.example.domain.model.ConsoleSystem
import com.example.ui.theme.ApkadeBgDark
import com.example.ui.theme.ApkadeCardElevatedDark
import com.example.ui.theme.ApkadeCyan
import com.example.ui.theme.ApkadeMidBlue
import com.example.ui.theme.ApkadeOutlineDark
import com.example.ui.theme.ApkadeViolet
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Original APKade vector illustration depicting a retro controller transforming
 * into a standalone glowing APK package in the violet-to-cyan brand palette.
 */
@Composable
fun OriginalControllerIllustration(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(width = 216.dp, height = 166.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Soft ambient dual-tone glow behind artwork
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(ApkadeViolet.copy(alpha = 0.24f), Color.Transparent),
                    center = Offset(w * 0.56f, h * 0.36f),
                    radius = w * 0.44f,
                ),
                radius = w * 0.44f,
                center = Offset(w * 0.56f, h * 0.36f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(ApkadeCyan.copy(alpha = 0.18f), Color.Transparent),
                    center = Offset(w * 0.36f, h * 0.72f),
                    radius = w * 0.36f,
                ),
                radius = w * 0.36f,
                center = Offset(w * 0.36f, h * 0.72f),
            )

            // Back phone / APK container frame
            val phoneLeft = w * 0.40f
            val phoneTop = h * 0.08f
            val phoneW = w * 0.38f
            val phoneH = h * 0.68f
            drawRoundRect(
                color = ApkadeCardElevatedDark,
                topLeft = Offset(phoneLeft, phoneTop),
                size = Size(phoneW, phoneH),
                cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
            )
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(ApkadeViolet.copy(alpha = 0.85f), ApkadeCyan.copy(alpha = 0.85f)),
                    start = Offset(phoneLeft, phoneTop),
                    end = Offset(phoneLeft + phoneW, phoneTop + phoneH),
                ),
                topLeft = Offset(phoneLeft, phoneTop),
                size = Size(phoneW, phoneH),
                cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
                style = Stroke(width = 2.dp.toPx()),
            )

            // Inner glowing app icon squircle on phone
            val badgeSize = phoneW * 0.52f
            val badgeLeft = phoneLeft + (phoneW - badgeSize) / 2f
            val badgeTop = phoneTop + phoneH * 0.24f
            drawRoundRect(
                brush = Brush.linearGradient(listOf(ApkadeViolet, ApkadeMidBlue, ApkadeCyan)),
                topLeft = Offset(badgeLeft, badgeTop),
                size = Size(badgeSize, badgeSize),
                cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
            )
            // Play triangle inside badge
            val playPath = Path().apply {
                moveTo(badgeLeft + badgeSize * 0.39f, badgeTop + badgeSize * 0.30f)
                lineTo(badgeLeft + badgeSize * 0.70f, badgeTop + badgeSize * 0.50f)
                lineTo(badgeLeft + badgeSize * 0.39f, badgeTop + badgeSize * 0.70f)
                close()
            }
            drawPath(playPath, color = Color.White)

            // Small decorative sparkle dots
            drawCircle(ApkadeCyan.copy(alpha = 0.8f), radius = 3.dp.toPx(), center = Offset(w * 0.85f, h * 0.22f))
            drawCircle(ApkadeViolet.copy(alpha = 0.85f), radius = 2.5.dp.toPx(), center = Offset(w * 0.16f, h * 0.24f))

            // Curved conversion arrow sweeping up-right from controller toward APK
            val arrowPath = Path().apply {
                moveTo(w * 0.18f, h * 0.48f)
                quadraticTo(w * 0.22f, h * 0.21f, w * 0.47f, h * 0.23f)
            }
            drawPath(
                path = arrowPath,
                brush = Brush.horizontalGradient(listOf(ApkadeViolet, ApkadeCyan)),
                style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            val headPath = Path().apply {
                moveTo(w * 0.42f, h * 0.15f)
                lineTo(w * 0.51f, h * 0.23f)
                lineTo(w * 0.42f, h * 0.31f)
            }
            drawPath(
                path = headPath,
                color = ApkadeCyan,
                style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )

            // Foreground retro gamepad silhouette
            val padLeft = w * 0.12f
            val padTop = h * 0.50f
            val padW = w * 0.74f
            val padH = h * 0.38f
            val padPath = Path().apply {
                moveTo(padLeft + padW * 0.18f, padTop)
                lineTo(padLeft + padW * 0.82f, padTop)
                cubicTo(
                    padLeft + padW * 0.96f, padTop,
                    padLeft + padW * 1.02f, padTop + padH * 0.38f,
                    padLeft + padW * 0.95f, padTop + padH * 0.82f,
                )
                cubicTo(
                    padLeft + padW * 0.90f, padTop + padH * 1.06f,
                    padLeft + padW * 0.74f, padTop + padH * 1.02f,
                    padLeft + padW * 0.67f, padTop + padH * 0.78f,
                )
                lineTo(padLeft + padW * 0.33f, padTop + padH * 0.78f)
                cubicTo(
                    padLeft + padW * 0.26f, padTop + padH * 1.02f,
                    padLeft + padW * 0.10f, padTop + padH * 1.06f,
                    padLeft + padW * 0.05f, padTop + padH * 0.82f,
                )
                cubicTo(
                    padLeft - padW * 0.02f, padTop + padH * 0.38f,
                    padLeft + padW * 0.04f, padTop,
                    padLeft + padW * 0.18f, padTop,
                )
                close()
            }
            drawPath(padPath, color = ApkadeBgDark)
            drawPath(
                padPath,
                color = ApkadeOutlineDark.copy(alpha = 0.95f),
                style = Stroke(width = 2.4.dp.toPx(), join = StrokeJoin.Round),
            )
            // Highlighted top rim on controller
            drawLine(
                brush = Brush.horizontalGradient(listOf(ApkadeViolet.copy(alpha = 0.6f), ApkadeCyan.copy(alpha = 0.6f))),
                start = Offset(padLeft + padW * 0.24f, padTop),
                end = Offset(padLeft + padW * 0.76f, padTop),
                strokeWidth = 2.2.dp.toPx(),
                cap = StrokeCap.Round,
            )

            // D-Pad (left)
            val dpCx = padLeft + padW * 0.24f
            val dpCy = padTop + padH * 0.44f
            val arm = 12.dp.toPx()
            val thick = 4.2.dp.toPx()
            val dpadColor = Color(0xFFE6ECFF)
            drawRoundRect(
                color = dpadColor,
                topLeft = Offset(dpCx - thick, dpCy - arm),
                size = Size(thick * 2f, arm * 2f),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            )
            drawRoundRect(
                color = dpadColor,
                topLeft = Offset(dpCx - arm, dpCy - thick),
                size = Size(arm * 2f, thick * 2f),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            )

            // Center menu pills
            val midY = padTop + padH * 0.46f
            drawLine(ApkadeOutlineDark, Offset(w * 0.44f, midY), Offset(w * 0.475f, midY), 3.dp.toPx(), StrokeCap.Round)
            drawLine(ApkadeOutlineDark, Offset(w * 0.51f, midY), Offset(w * 0.545f, midY), 3.dp.toPx(), StrokeCap.Round)

            // Face buttons (right) in violet/cyan brand palette
            val fbCx = padLeft + padW * 0.76f
            val fbCy = padTop + padH * 0.44f
            val spread = 9.dp.toPx()
            val btnR = 4.2.dp.toPx()
            drawCircle(ApkadeCyan, btnR, Offset(fbCx + spread, fbCy))
            drawCircle(ApkadeViolet, btnR, Offset(fbCx, fbCy + spread))
            drawCircle(ApkadeMidBlue, btnR, Offset(fbCx, fbCy - spread))
            drawCircle(ApkadeCyan.copy(alpha = 0.72f), btnR, Offset(fbCx - spread, fbCy))
        }
    }
}

private val SquircleShape: Shape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    val c = 0.14f
    moveTo(0f, h * 0.5f)
    cubicTo(0f, h * c, w * c, 0f, w * 0.5f, 0f)
    cubicTo(w * (1f - c), 0f, w, h * c, w, h * 0.5f)
    cubicTo(w, h * (1f - c), w * (1f - c), h, w * 0.5f, h)
    cubicTo(w * c, h, 0f, h * (1f - c), 0f, h * 0.5f)
    close()
}

private val RoundedSquareShape: Shape = RoundedCornerShape(percent = 24)
private val TeardropShape: Shape = RoundedCornerShape(topStartPercent = 50, topEndPercent = 50, bottomStartPercent = 50, bottomEndPercent = 12)

private data class DecodedIconPreview(
    val bitmap: Bitmap,
    val edgeColor: Color,
    val centerCrop: Boolean,
)

@Composable
fun AdaptiveIconPreviewRow(
    customIconPath: String?,
    system: ConsoleSystem,
    title: String,
    modifier: Modifier = Modifier,
) {
    var preview by remember { mutableStateOf<DecodedIconPreview?>(null) }

    LaunchedEffect(customIconPath) {
        preview = if (customIconPath.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                val file = File(customIconPath).takeIf { it.isFile } ?: return@withContext null
                val bmp = IconBitmapGenerator.decodePreservingAspect(file, 256) ?: return@withContext null
                val edge = IconBitmapGenerator.sampleEdgeColor(bmp)
                val ratio = bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()
                val nearlySquare = ratio in 0.90f..1.11f
                val transparentCorners = AndroidColor.alpha(bmp.getPixel(0, 0)) < 220 ||
                    AndroidColor.alpha(bmp.getPixel(bmp.width - 1, 0)) < 220 ||
                    AndroidColor.alpha(bmp.getPixel(0, bmp.height - 1)) < 220 ||
                    AndroidColor.alpha(bmp.getPixel(bmp.width - 1, bmp.height - 1)) < 220
                DecodedIconPreview(bmp, Color(edge), nearlySquare && !transparentCorners)
            }
        }
    }

    val shapes = listOf(
        CircleShape to stringResource(R.string.game_icon_circle),
        SquircleShape to stringResource(R.string.game_icon_squircle),
        RoundedSquareShape to stringResource(R.string.game_icon_rounded),
        TeardropShape to stringResource(R.string.game_icon_teardrop),
    )
    val initial = title.trim().firstOrNull()?.uppercaseChar()?.toString() ?: system.shortName.take(1)

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.Top,
    ) {
        shapes.forEach { (shape, label) ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f),
            ) {
                val current = preview
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(shape)
                        .background(
                            if (current != null) Brush.linearGradient(listOf(current.edgeColor, current.edgeColor.copy(alpha = 0.85f)))
                            else Brush.linearGradient(system.gradientColors)
                        )
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f), shape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (current != null) {
                        Image(
                            bitmap = current.bitmap.asImageBitmap(),
                            contentDescription = stringResource(R.string.cd_game_icon),
                            contentScale = if (current.centerCrop) ContentScale.Crop else ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(if (current.centerCrop) Modifier else Modifier.padding(6.dp)),
                        )
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = initial,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp,
                                lineHeight = 20.sp,
                            )
                            Text(
                                text = system.shortName,
                                color = Color.White.copy(alpha = 0.9f),
                                fontWeight = FontWeight.Bold,
                                fontSize = 8.sp,
                                lineHeight = 9.sp,
                                maxLines = 1,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
