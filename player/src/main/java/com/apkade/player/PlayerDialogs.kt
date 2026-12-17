package com.apkade.player

import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal class SaveBadgeView(context: Context) : View(context) {
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#00E5FF")
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }
    private val rect = RectF()

    init {
        val d = context.resources.displayMetrics.density
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#CC161A2B"))
            setStroke((1.5f * d).toInt().coerceAtLeast(1), Color.parseColor("#00E5FF"))
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val s = width.coerceAtMost(height).toFloat()
        if (s <= 0f) return
        val pad = s * 0.29f
        val left = (width - s) / 2f + pad
        val top = (height - s) / 2f + pad
        val inner = s - pad * 2f
        val sw = (s * 0.048f).coerceAtLeast(2f)
        strokePaint.strokeWidth = sw

        rect.set(left, top, left + inner, top + inner)
        canvas.drawRoundRect(rect, inner * 0.14f, inner * 0.14f, strokePaint)

        // Top shutter
        rect.set(left + inner * 0.24f, top + sw * 0.4f, left + inner * 0.72f, top + inner * 0.36f)
        canvas.drawRoundRect(rect, inner * 0.06f, inner * 0.06f, fillPaint)

        // Bottom label
        rect.set(left + inner * 0.22f, top + inner * 0.56f, left + inner * 0.78f, top + inner - sw * 0.4f)
        canvas.drawRoundRect(rect, inner * 0.06f, inner * 0.06f, strokePaint)
    }
}

internal object PlayerDialogs {
    private val bgCard = Color.parseColor("#161A2B")
    private val bgRow = Color.parseColor("#0F1220")
    private val bgBtn = Color.parseColor("#242A45")
    private val bgAccent = Color.parseColor("#7C4DFF")
    private val bgDanger = Color.parseColor("#5E2235")
    private val borderCyan = Color.parseColor("#00E5FF")
    private val textMuted = Color.parseColor("#8E98B5")

    private fun dp(ctx: Context, value: Int): Int = (value * ctx.resources.displayMetrics.density).toInt()

    private fun roundedBg(ctx: Context, color: Int, radiusDp: Int, strokeColor: Int? = null): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(ctx, radiusDp).toFloat()
            setColor(color)
            if (strokeColor != null) {
                setStroke(dp(ctx, 1).coerceAtLeast(1), strokeColor)
            }
        }
    }

    fun makeActionButton(
        ctx: Context,
        label: String,
        accent: Boolean = false,
        danger: Boolean = false,
        onClick: () -> Unit,
    ): Button = Button(ctx).apply {
        text = label
        isAllCaps = false
        setTextColor(Color.WHITE)
        minHeight = dp(ctx, 48)
        minimumHeight = dp(ctx, 48)
        background = roundedBg(
            ctx = ctx,
            color = when {
                accent -> bgAccent
                danger -> bgDanger
                else -> bgBtn
            },
            radiusDp = 14,
            strokeColor = if (accent) borderCyan else Color.parseColor("#2E3554"),
        )
        setPadding(dp(ctx, 14), dp(ctx, 10), dp(ctx, 14), dp(ctx, 10))
        setOnClickListener { onClick() }
    }

    private fun makeSmallButton(
        ctx: Context,
        label: String,
        enabled: Boolean = true,
        accent: Boolean = false,
        danger: Boolean = false,
        onClick: () -> Unit,
    ): Button = Button(ctx).apply {
        text = label
        isAllCaps = false
        textSize = 12f
        isEnabled = enabled
        alpha = if (enabled) 1f else 0.42f
        setTextColor(Color.WHITE)
        minHeight = dp(ctx, 48)
        minimumHeight = dp(ctx, 48)
        minWidth = dp(ctx, 48)
        minimumWidth = dp(ctx, 48)
        background = roundedBg(
            ctx = ctx,
            color = when {
                accent -> bgAccent
                danger -> bgDanger
                else -> bgBtn
            },
            radiusDp = 10,
        )
        setPadding(dp(ctx, 10), dp(ctx, 6), dp(ctx, 10), dp(ctx, 6))
        setOnClickListener { onClick() }
    }

    fun buildSaveSlotsDialog(
        ctx: Context,
        strings: PlayerStrings,
        slots: List<SaveSlotMeta>,
        onSave: (Int) -> Unit,
        onLoad: (Int) -> Unit,
        onDelete: (Int) -> Unit,
        onRestoreBackup: (Int) -> Unit,
        onClose: () -> Unit,
    ): AlertDialog {
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = if (strings.isRtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            setBackgroundColor(bgCard)
            setPadding(dp(ctx, 16), dp(ctx, 16), dp(ctx, 16), dp(ctx, 16))
        }

        container.addView(TextView(ctx).apply {
            text = "${strings.saveSlots} (1–${slots.size})"
            setTextColor(borderCyan)
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(ctx, 10))
        })

        val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.US)
        for (meta in slots) {
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedBg(ctx, bgRow, 14, Color.parseColor("#242A45"))
                setPadding(dp(ctx, 10), dp(ctx, 10), dp(ctx, 10), dp(ctx, 10))
            }

            val topRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val thumbView = ImageView(ctx).apply {
                background = roundedBg(ctx, bgBtn, 8)
                scaleType = ImageView.ScaleType.CENTER_CROP
                if (meta.thumbnail != null) setImageBitmap(meta.thumbnail)
            }
            topRow.addView(thumbView, LinearLayout.LayoutParams(dp(ctx, 68), dp(ctx, 48)).apply {
                marginEnd = dp(ctx, 10)
            })
            topRow.addView(TextView(ctx).apply {
                text = if (meta.exists) {
                    "#${meta.slot + 1} · ${fmt.format(Date(meta.updatedAtMillis))}"
                } else {
                    "#${meta.slot + 1} · ${strings.empty}"
                }
                setTextColor(if (meta.exists) Color.WHITE else textMuted)
                textSize = 14f
                typeface = if (meta.exists) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            card.addView(topRow)

            val actionsRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(ctx, 8), 0, 0)
            }
            val gap = dp(ctx, 6)
            actionsRow.addView(
                makeSmallButton(ctx, strings.save, enabled = true, accent = true) { onSave(meta.slot) },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = gap },
            )
            actionsRow.addView(
                makeSmallButton(ctx, strings.load, enabled = meta.exists) { onLoad(meta.slot) },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = gap },
            )
            if (meta.hasBackup) {
                actionsRow.addView(
                    makeSmallButton(ctx, strings.restoreBackup, enabled = true) { onRestoreBackup(meta.slot) },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = gap },
                )
            }
            actionsRow.addView(
                makeSmallButton(ctx, strings.delete, enabled = meta.exists || meta.hasBackup, danger = true) {
                    onDelete(meta.slot)
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT),
            )
            card.addView(actionsRow)

            container.addView(
                card,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(ctx, 8)
                },
            )
        }

        container.addView(
            makeActionButton(ctx, strings.close) { onClose() },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(ctx, 4)
            },
        )

        val scroll = ScrollView(ctx).apply { addView(container) }
        return AlertDialog.Builder(ctx)
            .setView(scroll)
            .setOnCancelListener { onClose() }
            .create()
    }

    fun buildLanguageDialog(
        ctx: Context,
        strings: PlayerStrings,
        currentTag: String,
        onSelected: (String) -> Unit,
    ): AlertDialog {
        val tags = PlayerStrings.supportedTags
        val labels = tags.map { tag -> PlayerStrings.nativeName(tag, strings) }.toTypedArray()
        val checkedIdx = tags.indexOf(currentTag.lowercase(Locale.US)).coerceAtLeast(0)
        return AlertDialog.Builder(ctx)
            .setTitle(strings.language)
            .setSingleChoiceItems(labels, checkedIdx) { dialog, which ->
                dialog.dismiss()
                onSelected(tags[which])
            }
            .setNegativeButton(strings.cancel, null)
            .create()
    }
}
