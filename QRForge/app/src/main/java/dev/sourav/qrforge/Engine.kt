package dev.sourav.qrforge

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

fun render(value: String, ink: Int, rounded: Boolean, style: Design = Design(), pixels: Int = 1440): Bitmap {
    val matrix = QroseEncoders.QR(QrErrorCorrection.M).encode(value)
    val n = matrix.width
    val border = if(style.frame.isBlank()) 4 else 8
    val scale = pixels / (n + 2*border)
    val size = scale * (n + 2*border)
    val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    canvas.drawColor(Color.WHITE)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink }
    val gradient = if(style.gradient) LinearGradient(0f,0f,size.toFloat(),size.toFloat(),ink,0xff71218e.toInt(),Shader.TileMode.CLAMP) else null
    for (y in 0 until n) for (x in 0 until n) {
        if (!matrix[x,y]) continue
        val left = (x + border.toFloat()) * scale
        val top = (y + border.toFloat()) * scale
        val finder = (x < 8 && y < 8) || (x >= n-8 && y < 8) || (x < 8 && y >= n-8)
        paint.shader = if(finder) null else gradient
        val radius = if (finder && style.eyes) scale * .24f else if (style.dots && !finder) scale * .48f else if (rounded && !finder) scale * .32f else 0f
        canvas.drawRoundRect(left, top, left + scale, top + scale, radius, radius, paint)
    }
    paint.shader = null
    style.logo?.let {
        val r = size / 16
        val m = size / 2
        paint.color = Color.WHITE
        canvas.drawRect((m-r-scale).toFloat(),(m-r-scale).toFloat(),(m+r+scale).toFloat(),(m+r+scale).toFloat(),paint)
        canvas.drawBitmap(it,null,Rect(m-r,m-r,m+r,m+r),null)
    }
    if (style.frame.isNotBlank()) {
        paint.color = ink
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = size * .008f
        canvas.drawRect(0f,0f,size.toFloat(),size.toFloat(),paint)
        paint.style = Paint.Style.FILL
        paint.textSize = minOf(scale * 1.55f,size*.038f)
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText(style.frame.take(24), size/2f,size-scale*.65f,paint)
    }
    return output
}

fun Context.imageFile(name: String) = File(File(cacheDir,"images").apply { mkdirs() },name)
fun Context.imageUri(name: String): Uri =
    FileProvider.getUriForFile(this,"$packageName.files",imageFile(name))

fun decode(image: InputImage, complete: (List<String>) -> Unit) {
    val options = BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
    val scanner = BarcodeScanning.getClient(options)
    scanner.process(image).addOnCompleteListener {
        scanner.close()
        complete(if (it.isSuccessful) it.result.mapNotNull { code -> code.rawValue } else emptyList())
    }
}

