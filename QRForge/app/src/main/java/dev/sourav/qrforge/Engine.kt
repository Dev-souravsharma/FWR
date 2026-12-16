package dev.sourav.qrforge

import android.content.Context
import android.graphics.*
import android.net.Uri
import androidx.core.content.FileProvider
import com.caverock.androidsvg.SVG
import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Base64

data class Draft(val content:String,val svg:String,val preview:Bitmap,val readable:Boolean)

fun raster(svg:String,side:Int):Bitmap {
    val bitmap=Bitmap.createBitmap(side,side,Bitmap.Config.ARGB_8888)
    SVG.getFromString(svg).renderToCanvas(Canvas(bitmap),RectF(0f,0f,side.toFloat(),side.toFloat()))
    return bitmap
}

fun verifies(pic:Bitmap,expected:String):Boolean{
    val side=pic.width
    val pixels=IntArray(side*side)
    pic.getPixels(pixels,0,side,0,0,side,side)
    return runCatching {
        val reader=QRCodeReader()
        val src=RGBLuminanceSource(side,side,pixels)
        reader.decode(BinaryBitmap(HybridBinarizer(src))).text==expected
    }.getOrDefault(false)
}

fun draft(content:String,style:Style,logo:String?):Draft{
    val svg=artwork(content,style,logo)
    val preview=raster(svg,768)
    return Draft(content,svg,preview,verifies(preview,content))
}

fun Context.readLogo(uri:Uri):String {
    val opts=BitmapFactory.Options().apply{inJustDecodeBounds=true}
    fun decode()=contentResolver.openInputStream(uri)!!.use {BitmapFactory.decodeStream(it,null,opts)}
    decode()
    require(opts.outWidth>0 && opts.outHeight>0)
    while(maxOf(opts.outWidth,opts.outHeight)/opts.inSampleSize>640)opts.inSampleSize*=2
    opts.inJustDecodeBounds=false
    val src=requireNotNull(decode())
    val out=Bitmap.createBitmap(320,320,Bitmap.Config.ARGB_8888)
    val scale=320f/maxOf(src.width,src.height)
    val x=(320-src.width*scale)/2
    val y=(320-src.height*scale)/2
    Canvas(out).drawBitmap(src,null,RectF(x,y,320-x,320-y),Paint(Paint.FILTER_BITMAP_FLAG))
    return ByteArrayOutputStream().use {
        out.compress(Bitmap.CompressFormat.PNG,100,it)
        Base64.getEncoder().encodeToString(it.toByteArray())
    }
}

fun Draft.bytes(vector:Boolean):ByteArray{
    check(readable)
    val large=raster(svg,2048)
    check(verifies(large,content)){"Try a simpler design before exporting."}
    if(vector)return svg.toByteArray()
    return ByteArrayOutputStream().use {
        check(large.compress(Bitmap.CompressFormat.PNG,100,it))
        it.toByteArray()
    }
}

fun Context.sharedPng(data:ByteArray):Uri{
    val dir=File(cacheDir,"images").apply{mkdirs()}
    dir.listFiles()?.filter{it.lastModified()<System.currentTimeMillis()-86400000L}?.forEach{it.delete()}
    val file=File.createTempFile("QRForge-", ".png",dir)
    file.writeBytes(data)
    return FileProvider.getUriForFile(this,"$packageName.files",file)
}
