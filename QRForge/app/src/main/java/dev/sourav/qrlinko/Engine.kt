package dev.sourav.qrlinko

import android.content.Context
import android.graphics.*
import android.net.Uri
import androidx.core.content.FileProvider
import com.google.mlkit.vision.barcode.*
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import io.github.alexzhirkevich.qrose.QroseEncoders
import io.github.alexzhirkevich.qrose.matrix.QR
import io.github.alexzhirkevich.qrose.matrix.qr.QrErrorCorrection
import java.io.File

fun render(value: String, ink: Int, rounded: Boolean): Bitmap {
    val matrix = QroseEncoders.QR(QrErrorCorrection.M).encode(value)
    val n = matrix.width
    val scale = 1440 / (n + 8)
    val size = scale * (n + 8)
    val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    canvas.drawColor(Color.WHITE)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink }
    for (y in 0 until n) for (x in 0 until n) {
        if (!matrix[x,y]) continue
        val left = (x + 4f) * scale
        val top = (y + 4f) * scale
        val finder = (x < 8 && y < 8) || (x >= n-8 && y < 8) || (x < 8 && y >= n-8)
        val radius = if (rounded && !finder) scale * .32f else 0f
        canvas.drawRoundRect(left, top, left + scale, top + scale, radius, radius, paint)
    }
    return output
}

fun Context.imageFile(name: String) = File(File(cacheDir,"images").apply { mkdirs() },name)
fun Context.imageUri(name: String): Uri =
    FileProvider.getUriForFile(this,"$packageName.files",imageFile(name))

fun decode(image: InputImage, complete: (String?) -> Unit) {
    val options = BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
    val scanner = BarcodeScanning.getClient(options)
    scanner.process(image).addOnCompleteListener {
        scanner.close()
        complete(if (it.isSuccessful) it.result.firstOrNull()?.rawValue else null)
    }
}
