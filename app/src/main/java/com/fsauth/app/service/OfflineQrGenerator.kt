package com.fsauth.app.service

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.fsauth.app.crypto.TotpEngine
import com.fsauth.app.domain.model.VaultItem
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.ByteArrayOutputStream

/**
 * 100% offline QR code generator backed by bundled ZXing Core for single-item 2FA export.
 */
object OfflineQrGenerator {

    fun buildExportOtpAuthUri(item: VaultItem): String {
        val parsed = TotpEngine.parse(item.totpSecret)
        val enriched = parsed.copy(
            issuer = parsed.issuer.ifBlank { item.title.trim() },
            accountName = parsed.accountName.ifBlank { item.username.trim() }
        )
        return TotpEngine.toOtpAuthUri(enriched)
    }

    fun encodeQrMatrix(payload: String, sizePx: Int = 512): BitMatrix {
        require(payload.isNotBlank()) { "二维码内容不能为空" }
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 2
        )
        return QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
    }

    fun generateQrBitmap(payload: String, sizePx: Int = 720): Bitmap {
        val matrix = encodeQrMatrix(payload, sizePx)
        val width = matrix.width
        val height = matrix.height
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val rowOffset = y * width
            for (x in 0 until width) {
                pixels[rowOffset + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
            }
        }
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }
    }

    fun renderExportCardPngBytes(
        payload: String,
        title: String,
        accountName: String
    ): ByteArray {
        val cardW = 900
        val cardH = 1060
        val qrSize = 720
        val qrBitmap = generateQrBitmap(payload, qrSize)

        val card = Bitmap.createBitmap(cardW, cardH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(card)
        canvas.drawColor(Color.WHITE)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E5E7EB")
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        val qrLeft = (cardW - qrSize) / 2f
        val qrTop = 70f
        canvas.drawRoundRect(
            RectF(qrLeft - 14f, qrTop - 14f, qrLeft + qrSize + 14f, qrTop + qrSize + 14f),
            28f,
            28f,
            borderPaint
        )
        canvas.drawBitmap(qrBitmap, qrLeft, qrTop, null)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 44f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6B7280")
            textSize = 30f
            textAlign = Paint.Align.CENTER
        }
        val safeTitle = title.trim().ifBlank { "两步验证" }.take(28)
        val safeAccount = accountName.trim().take(36)
        canvas.drawText(safeTitle, cardW / 2f, qrTop + qrSize + 88f, titlePaint)
        if (safeAccount.isNotEmpty()) {
            canvas.drawText(safeAccount, cardW / 2f, qrTop + qrSize + 142f, subPaint)
        }

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#9CA3AF")
            textSize = 24f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("FSAuth · 请妥善保管此验证器二维码", cardW / 2f, cardH - 36f, footerPaint)

        val out = ByteArrayOutputStream()
        card.compress(Bitmap.CompressFormat.PNG, 100, out)
        qrBitmap.recycle()
        card.recycle()
        return out.toByteArray()
    }
}
