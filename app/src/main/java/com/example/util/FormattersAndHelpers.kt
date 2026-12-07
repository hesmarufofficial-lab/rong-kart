package com.example.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.core.net.toUri
import com.example.data.model.Order
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

object PriceFormatter {
    fun format(amount: Double): String {
        val formatter = NumberFormat.getCurrencyInstance(Locale.US)
        return formatter.format(amount)
    }

    fun formatTimestamp(date: Date?): String {
        if (date == null) return "Just now"
        return SimpleDateFormat("MMM dd, yyyy • hh:mm a", Locale.getDefault()).format(date)
    }
}

object ImageCompressor {
    private const val MAX_DIMENSION = 420
    private const val MAX_BASE64_LENGTH = 160_000

    suspend fun compressUriToDataUri(context: Context, uri: Uri): String? =
        withContext(Dispatchers.IO) {
            try {
                val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, boundsOptions)
                }
                val srcW = boundsOptions.outWidth
                val srcH = boundsOptions.outHeight
                if (srcW <= 0 || srcH <= 0) return@withContext null

                var sampleSize = 1
                while (max(srcW / sampleSize, srcH / sampleSize) > MAX_DIMENSION * 2) {
                    sampleSize *= 2
                }

                val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOptions)
                } ?: return@withContext null

                val scale = minOf(
                    1f,
                    MAX_DIMENSION.toFloat() / max(decoded.width, decoded.height).toFloat()
                )
                val scaled = if (scale < 1f) {
                    Bitmap.createScaledBitmap(
                        decoded,
                        (decoded.width * scale).toInt().coerceAtLeast(1),
                        (decoded.height * scale).toInt().coerceAtLeast(1),
                        true
                    ).also { if (it !== decoded) decoded.recycle() }
                } else {
                    decoded
                }

                var quality = 72
                var encoded = ""
                val baos = ByteArrayOutputStream()
                while (quality >= 35) {
                    baos.reset()
                    scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                    encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                    if (encoded.length <= MAX_BASE64_LENGTH) break
                    quality -= 12
                }
                scaled.recycle()

                if (encoded.isEmpty() || encoded.length > 220_000) null
                else "data:image/jpeg;base64,$encoded"
            } catch (_: Exception) {
                null
            }
        }
}

object WhatsAppHelper {
    fun buildOrderMessage(order: Order, storeName: String): String {
        val sb = StringBuilder()
        sb.appendLine("*$storeName - New Order*")
        if (order.id.isNotBlank()) {
            sb.appendLine("Order ID: #${order.id.take(8).uppercase(Locale.US)}")
        }
        sb.appendLine()
        sb.appendLine("*Items:*")
        order.items.forEachIndexed { idx, item ->
            sb.appendLine(
                "${idx + 1}. ${item.productName} (${item.category}) x${item.quantity} — ${
                    PriceFormatter.format(item.unitPrice * item.quantity)
                }"
            )
        }
        sb.appendLine()
        if (order.totalDiscount > 0.0) {
            sb.appendLine("Subtotal: ${PriceFormatter.format(order.subtotal)}")
            sb.appendLine("Discount Saved: -${PriceFormatter.format(order.totalDiscount)}")
        }
        sb.appendLine("*Total Payable: ${PriceFormatter.format(order.totalPrice)}*")
        sb.appendLine()
        sb.appendLine("*Customer Details:*")
        sb.appendLine("Name: ${order.customerName}")
        sb.appendLine("Phone: ${order.customerPhone}")
        sb.appendLine("Address: ${order.deliveryAddress}")
        if (order.notes.isNotBlank()) {
            sb.appendLine("Notes: ${order.notes}")
        }
        return sb.toString().trim()
    }

    fun openWhatsAppOrder(
        context: Context,
        order: Order,
        merchantNumber: String,
        storeName: String
    ): Boolean {
        val message = buildOrderMessage(order, storeName)
        val encoded = Uri.encode(message)
        val digits = merchantNumber.filter { it.isDigit() }
        val url = if (digits.length >= 7) {
            "https://wa.me/$digits?text=$encoded"
        } else {
            "https://api.whatsapp.com/send?text=$encoded"
        }

        val viewIntent = Intent(Intent.ACTION_VIEW, url.toUri()).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(viewIntent)
            true
        } catch (_: ActivityNotFoundException) {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return try {
                context.startActivity(
                    Intent.createChooser(shareIntent, "Send Order via WhatsApp").apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
                true
            } catch (_: Exception) {
                false
            }
        }
    }
}
