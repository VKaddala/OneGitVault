package io.onegitvault.app.data

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.widget.Toast
import androidx.core.content.FileProvider
import io.onegitvault.app.ui.theme.formatCompactCount
import java.io.File
import java.io.FileOutputStream

object ShareHelper {

    fun copyText(context: Context, label: String, text: String, toastMessage: String = "Copied to clipboard") {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, toastMessage, Toast.LENGTH_SHORT).show()
    }

    fun shareText(context: Context, title: String, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun openExternalUrl(context: Context, rawUrl: String) {
        try {
            val uri = Uri.parse(rawUrl.trim())
            if (uri.scheme == "https" || uri.scheme == "http") {
                val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        } catch (_: Exception) {
        }
    }

    fun shareGeneratedFile(context: Context, filename: String, content: String, mimeType: String = "text/plain") {
        try {
            val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeName = File(filename).name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val file = File(outDir, safeName)
            file.writeText(content)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, safeName)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(
                Intent.createChooser(intent, "Export $safeName").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (e: Exception) {
            Toast.makeText(context, "Export failed: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareDevDnaCardImage(
        context: Context,
        dna: DevDnaSnapshot,
        userHandle: String = "",
        topVaultRepos: List<String> = emptyList(),
    ) {
        var bmp: Bitmap? = null
        try {
            val width = 1080
            val height = 740
            bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)

            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, width.toFloat(), height.toFloat(),
                    intArrayOf(Color.parseColor("#090D16"), Color.parseColor("#111827"), Color.parseColor("#0F2744")),
                    null,
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), 42f, 42f, bgPaint)

            // Top gradient accent bar
            val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, width.toFloat(), 0f,
                    intArrayOf(Color.parseColor("#38BDF8"), Color.parseColor("#818CF8"), Color.parseColor("#34D399")),
                    null,
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRoundRect(RectF(68f, 46f, width - 68f, 54f), 4f, 4f, barPaint)

            val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#38BDF8")
                textSize = 27f
                typeface = Typeface.DEFAULT_BOLD
            }
            val headerRight = if (userHandle.isNotBlank()) "ONEGITVAULT DEV DNA  ·  @$userHandle" else "ONEGITVAULT · DEV DNA RECEIPT"
            canvas.drawText(headerRight, 68f, 108f, accentPaint)

            val rankPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 60f
                typeface = Typeface.DEFAULT_BOLD
            }
            canvas.drawText(dna.rank.title, 68f, 186f, rankPaint)

            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#94A3B8")
                textSize = 31f
            }
            canvas.drawText(dna.personaHeadline, 68f, 234f, subPaint)

            // Rank Progress Track
            val barTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1E293B") }
            val progressRect = RectF(68f, 260f, width - 68f, 276f)
            canvas.drawRoundRect(progressRect, 8f, 8f, barTrackPaint)
            val fillRatio = (dna.progressPct / 100f).coerceIn(0.04f, 1f)
            val fillRight = 68f + (width - 136f) * fillRatio
            canvas.drawRoundRect(RectF(68f, 260f, fillRight, 276f), 8f, 8f, barPaint)

            val cardBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1E293B")
            }
            canvas.drawRoundRect(RectF(68f, 310f, 362f, 464f), 24f, 24f, cardBg)
            canvas.drawRoundRect(RectF(394f, 310f, 686f, 464f), 24f, 24f, cardBg)
            canvas.drawRoundRect(RectF(718f, 310f, 1012f, 464f), 24f, 24f, cardBg)

            val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F59E0B")
                textSize = 46f
                typeface = Typeface.DEFAULT_BOLD
            }
            val lblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#CBD5E1")
                textSize = 23f
            }

            canvas.drawText("${dna.streakDays}d (Best ${dna.bestStreak}d)", 96f, 382f, numPaint.apply { textSize = 36f })
            canvas.drawText("Daily Streak", 96f, 428f, lblPaint)

            numPaint.apply {
                color = Color.parseColor("#38BDF8")
                textSize = 46f
            }
            canvas.drawText("${dna.totalReviewed}", 426f, 384f, numPaint)
            canvas.drawText("Repos Explored", 426f, 428f, lblPaint)

            numPaint.color = Color.parseColor("#34D399")
            canvas.drawText("${dna.totalSaved}", 750f, 384f, numPaint)
            canvas.drawText("Vaulted Repos", 750f, 428f, lblPaint)

            val stackText = if (dna.topLanguages.isEmpty()) "Top Stack: Open Source" else "Top Stack: ${dna.topLanguages.joinToString(" · ")}"
            canvas.drawText(stackText, 68f, 526f, subPaint.apply { color = Color.parseColor("#E2E8F0"); textSize = 29f })

            if (topVaultRepos.isNotEmpty()) {
                val picks = "Top Picks: ${topVaultRepos.take(3).joinToString(" · ")}"
                val picksPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#93C5FD")
                    textSize = 26f
                }
                val picksLayout = StaticLayout.Builder.obtain(picks, 0, picks.length, picksPaint, width - 136)
                    .setMaxLines(2)
                    .build()
                canvas.save()
                canvas.translate(68f, 558f)
                picksLayout.draw(canvas)
                canvas.restore()
            }

            canvas.drawText(
                dna.rank.nextTitle?.let { "Next Milestone: $it (${dna.progressPct}%)" } ?: "Vault Legend Unlocked ★",
                68f,
                height - 42f,
                lblPaint.apply { color = Color.parseColor("#94A3B8") },
            )

            val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val outFile = File(outDir, "onegitvault-dev-dna.png")
            FileOutputStream(outFile).use { fos -> bmp.compress(Bitmap.CompressFormat.PNG, 100, fos) }

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, dna.shareText)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(
                Intent.createChooser(intent, "Share Your Dev DNA Card").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (_: Throwable) {
            shareText(context, "My OneGitVault Dev DNA", dna.shareText)
        } finally {
            bmp?.recycle()
        }
    }

    fun shareQrInviteImage(context: Context, roomName: String, deepLink: String, fallbackCode: String) {
        var bmp: Bitmap? = null
        try {
            val matrix = QrCodeUtil.encode(deepLink)
            val size = 800
            bmp = Bitmap.createBitmap(size, size + 200, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.parseColor("#0D1117"))

            val qrCard = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            canvas.drawRoundRect(RectF(60f, 60f, size - 60f, size - 60f), 32f, 32f, qrCard)

            val qrPad = 96f
            val qrSpan = size - qrPad * 2f
            val modSize = qrSpan / matrix.size.toFloat()
            val modPaint = Paint().apply { color = Color.parseColor("#0D1117"); style = Paint.Style.FILL }
            for (r in matrix.indices) {
                for (c in matrix[r].indices) {
                    if (matrix[r][c]) {
                        val l = qrPad + c * modSize
                        val t = qrPad + r * modSize
                        canvas.drawRect(l, t, l + modSize + 0.4f, t + modSize + 0.4f, modPaint)
                    }
                }
            }

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 38f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(roomName.take(32), size / 2f, size + 36f, titlePaint)
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#38BDF8")
                textSize = 26f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("Scan QR in OneGitVault · Friends Co-Watch", size / 2f, size + 88f, subPaint)
            val codePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#94A3B8")
                textSize = 22f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("Code: $fallbackCode", size / 2f, size + 132f, codePaint)

            val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val outFile = File(outDir, "onegitvault-room-qr.png")
            FileOutputStream(outFile).use { fos -> bmp.compress(Bitmap.CompressFormat.PNG, 100, fos) }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, "Join \"$roomName\" on OneGitVault:\n$deepLink\nOr paste code: $fallbackCode")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(
                Intent.createChooser(intent, "Share Watch Room QR").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (_: Throwable) {
            shareText(context, "Join $roomName", "$deepLink\n$fallbackCode")
        } finally {
            bmp?.recycle()
        }
    }

    fun shareRepoCardImage(context: Context, repo: Repository, summary: ReadmeSummary? = null) {
        var bmp: Bitmap? = null
        try {
            val width = 1080
            val height = 740
            bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)

            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, width.toFloat(), height.toFloat(),
                    intArrayOf(
                        Color.parseColor("#0B0F19"),
                        Color.parseColor("#131A2D"),
                        Color.parseColor("#1D234D"),
                    ),
                    null,
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), 42f, 42f, bgPaint)

            // Top gradient accent stripe
            val stripePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, width.toFloat(), 0f,
                    intArrayOf(Color.parseColor("#6366F1"), Color.parseColor("#38BDF8")),
                    null,
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRoundRect(RectF(64f, 48f, width - 64f, 58f), 6f, 6f, stripePaint)

            val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#818CF8")
                textSize = 26f
                typeface = Typeface.DEFAULT_BOLD
            }
            val ownerHandle = "@${repo.owner.login.ifBlank { repo.fullName.substringBefore('/') }}"
            canvas.drawText("ONEGITVAULT SPOTLIGHT  ·  $ownerHandle", 64f, 118f, tagPaint)

            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 58f
                typeface = Typeface.DEFAULT_BOLD
            }
            val titleLayout = StaticLayout.Builder.obtain(repo.name, 0, repo.name.length, titlePaint, width - 128)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setMaxLines(2)
                .build()
            canvas.save()
            canvas.translate(64f, 146f)
            titleLayout.draw(canvas)
            canvas.restore()

            val pillY = 146f + titleLayout.height + 24f
            val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1E293B") }
            val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#E2E8F0")
                textSize = 26f
                typeface = Typeface.DEFAULT_BOLD
            }
            val statsLine = buildString {
                if (!repo.language.isNullOrBlank()) append("${repo.language}  ·  ")
                append("★ ${formatCompactCount(repo.stargazersCount)} stars  ·  ")
                append("${formatCompactCount(repo.forksCount)} forks")
            }
            val statsWidth = pillTextPaint.measureText(statsLine) + 48f
            canvas.drawRoundRect(RectF(64f, pillY, 64f + statsWidth, pillY + 52f), 26f, 26f, pillPaint)
            canvas.drawText(statsLine, 88f, pillY + 35f, pillTextPaint)

            val descText = summary?.headline?.takeIf { it.isNotBlank() }
                ?: repo.description?.takeIf { it.isNotBlank() }
                ?: "Open-source project built for developers on GitHub."
            val descPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#CBD5E1")
                textSize = 33f
            }
            val descY = pillY + 84f
            val descLayout = StaticLayout.Builder.obtain(descText, 0, descText.length, descPaint, width - 128)
                .setLineSpacing(6f, 1.0f)
                .setMaxLines(4)
                .build()
            canvas.save()
            canvas.translate(64f, descY)
            descLayout.draw(canvas)
            canvas.restore()

            val highlight = summary?.highlights?.firstOrNull()
            if (!highlight.isNullOrBlank()) {
                val hlBoxTop = (descY + descLayout.height + 28f).coerceAtMost(height - 150f)
                val hlPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#93C5FD")
                    textSize = 26f
                }
                val hlText = "✦  $highlight"
                val hlLayout = StaticLayout.Builder.obtain(hlText, 0, hlText.length, hlPaint, width - 148)
                    .setMaxLines(2)
                    .build()
                canvas.drawRoundRect(
                    RectF(64f, hlBoxTop, width - 64f, (hlBoxTop + hlLayout.height + 32f).coerceAtMost(height - 72f)),
                    20f, 20f, pillPaint,
                )
                canvas.save()
                canvas.translate(80f, hlBoxTop + 16f)
                hlLayout.draw(canvas)
                canvas.restore()
            }

            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#94A3B8")
                textSize = 24f
            }
            canvas.drawText("github.com/${repo.fullName}", 64f, height - 36f, footerPaint)

            val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val outFile = File(outDir, "onegitvault-spotlight-card.png")
            FileOutputStream(outFile).use { fos -> bmp.compress(Bitmap.CompressFormat.PNG, 100, fos) }

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, "${repo.fullName} — ${repo.htmlUrl}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(
                Intent.createChooser(intent, "Share ${repo.name} Card").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (_: Throwable) {
            shareText(context, repo.fullName, "${repo.fullName} — ${repo.htmlUrl}")
        } finally {
            bmp?.recycle()
        }
    }
}
