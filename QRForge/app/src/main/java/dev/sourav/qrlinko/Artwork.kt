package dev.sourav.qrlinko

import io.github.alexzhirkevich.qrose.QroseEncoders
import io.github.alexzhirkevich.qrose.matrix.QR
import io.github.alexzhirkevich.qrose.matrix.qr.QrErrorCorrection
import kotlin.math.pow

val patterns=listOf("Square","Soft","Dots","Diamond","Heart","Drop")
val eyes=listOf("Classic","Rounded","Circle","Leaf","Inset","Button")
data class Style(val ink:String="122344",val end:String="00695C",val paper:String="FFFFFF",
                 val blend:Boolean=false,val pattern:Int=1,val eye:Int=1)
val presets=linkedMapOf(
    "Ink" to Style(pattern=0,eye=0),
    "Lagoon" to Style(blend=true),
    "Mulberry" to Style("541451","A11851","FFF6FA",true,4,3),
    "Iris" to Style("302086","124B94","F4F6FF",true,2,2),
    "Forest" to Style("06483B","08583D","F1FFF5",false,5,5),
    "Copper" to Style("712B10","872E15","FFF7ED",true,3,4)
)
private fun light(hex:String):Double {
    require(hex.matches(Regex("[a-fA-F0-9]{6}"))){"Enter six hex digits per color."}
    fun channel(i:Int):Double{
        val v=hex.substring(i,i+2).toInt(16)/255.0
        return if(v<=.04045)v/12.92 else ((v+.055)/1.055).pow(2.4)
    }
    return .2126*channel(0)+.7152*channel(2)+.0722*channel(4)
}

fun artwork(content:String,s:Style,logo:String?=null):String {
    val dark=maxOf(light(s.ink),if(s.blend)light(s.end) else 0.0)
    require((light(s.paper)+.05)/(dark+.05)>=4.5){"Use darker ink or a lighter background."}
    require(content.isNotEmpty() && content.toByteArray().size<=1200){"Use 1–1200 bytes of content."}
    val matrix=QroseEncoders.QR(QrErrorCorrection.H).encode(content)
    val n=matrix.width
    val size=(n+8)*100
    val paths=StringBuilder()
    for(y in 0 until n)for(x in 0 until n){
        if(!matrix[x,y] || (x<7 && (y<7 || y>=n-7)) || (y<7 && x>=n-7))continue
        val a=(x+4)*100
        val b=(y+4)*100
        val shape=if(x==6 || y==6)0 else s.pattern
        paths.append(when(shape){
            1 -> "M${a+23} ${b}h54q23 0 23 23v54q0 23 -23 23h-54q-23 0 -23 -23v-54q0 -23 23 -23z"
            2 -> "M${a+50} ${b}a50 50 0 1 0 0 100a50 50 0 1 0 0 -100z"
            3 -> "M${a+35} ${b}h30l35 35v30l-35 35h-30l-35 -35v-30z"
            4 -> "M${a+50} ${b+100}C${a-44} ${b+35} ${a+12} ${b-23} ${a+50} ${b+13}C${a+88} ${b-23} ${a+144} ${b+35} ${a+50} ${b+100}z"
            5 -> "M$a ${b}h50a50 50 0 1 1 -50 50z"
            else -> "M$a ${b}h100v100h-100z"
        })
    }
    val ink="#"+s.ink
    val bg="#"+s.paper
    return buildString {
        append("""<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" width="2048" height="2048" viewBox="0 0 $size $size">""")
        append("""<rect width="$size" height="$size" fill="$bg"/>""")
        if(s.blend)append("""<defs><linearGradient id="ink" x1="0%" y1="0%" x2="100%" y2="100%"><stop offset="0%" stop-color="$ink"/><stop offset="100%" stop-color="#${s.end}"/></linearGradient></defs>""")
        val fill=if(s.blend)"url(#ink)" else ink
        append("""<path fill="$fill" d="$paths"/>""")
        for((x,y) in listOf(400 to 400,(n-3)*100 to 400,400 to (n-3)*100)){
            for(i in 0..2){
                val a=x+i*100
                val b=y+i*100
                val w=700-200*i
                val color=if(i==1)bg else ink
                val r=when(s.eye){1->w/4;2->w/2;4->if(i==2)0 else w/3;5->if(i==2)150 else 0;else->0}
                if(s.eye==3)append("""<path fill="$color" d="M$a ${b}h${w/2}q${w/2} 0 ${w/2} ${w/2}v${w/2}h-${w/2}q-${w/2} 0 -${w/2} -${w/2}z"/>""")
                else append("""<rect x="$a" y="$b" width="$w" height="$w" rx="$r" ry="$r" fill="$color"/>""")
            }
        }
        if(logo!=null){
            val w=n*14
            val t=(size-w)/2
            require(logo.matches(Regex("[A-Za-z0-9+/=]+")))
            append("""<rect x="${t-40}" y="${t-40}" width="${w+80}" height="${w+80}" fill="$bg" rx="70" ry="70"/>""")
            append("""<image x="$t" y="$t" width="$w" height="$w" xlink:href="data:image/png;base64,$logo"/>""")
        }
        append("</svg>")
    }
}
