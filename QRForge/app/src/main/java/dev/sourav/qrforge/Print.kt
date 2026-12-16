package dev.sourav.qrforge

import android.content.*
import android.graphics.*
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await
import java.io.*

import android.graphics.pdf.PdfDocument
import io.github.alexzhirkevich.qrose.QroseEncoders
import io.github.alexzhirkevich.qrose.matrix.QR
import io.github.alexzhirkevich.qrose.matrix.qr.QrErrorCorrection
import org.apache.commons.csv.CSVFormat

fun pdf(out:OutputStream,w:Int,h:Int,count:Int,draw:(Canvas,Int)->Unit){
    val doc=PdfDocument()
    try {
        repeat(count){ i ->
            val page=doc.startPage(PdfDocument.PageInfo.Builder(w,h,i+1).create())
            try { draw(page.canvas,i) } finally { doc.finishPage(page) }
        }
        doc.writeTo(out)
    } finally {doc.close()}
}
fun svg(text:String,ink:Int,out:OutputStream){
    val m=QroseEncoders.QR(QrErrorCorrection.M).encode(text)
    val n=m.width+8
    out.write(buildString{
        append("""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 $n $n"><rect width="$n" height="$n" fill="white"/><path fill="#${"%06x".format(ink and 0xffffff)}" d="""")
        for(y in 4 until n-4) for(x in 4 until n-4) if(m[x-4,y-4]) append("M$x ${y}h1v1h-1z")
        append("\"/></svg>")
    }.toByteArray())
}

@Composable fun Business(){
    val fields=remember{mutableStateMapOf<String,String>()}
    var logo by remember{mutableStateOf<Bitmap?>(null)}
    var theme by remember{mutableStateOf("Ocean")}
    var size by remember{mutableStateOf("A4")}
    listOf("Store","UPI ID","Phone","Menu URL","Review URL","WhatsApp","Thank you message").forEach { key ->
        Field(key,fields[key].orEmpty()){fields[key]=it.take(200)}
    }
    Logo { logo=it }
    Strip { listOf("Ocean","Diwali","Holi").forEach{ FilterChip(theme==it,{theme=it},{Text(it)}) } }
    Strip { listOf("A4","A5","Counter").forEach{ FilterChip(size==it,{size=it},{Text(it)}) } }
    Strip { listOf("Scan to pay","भुगतान करें","ਭੁਗਤਾਨ ਕਰੋ","ચુકવણી કરો").forEach { t ->
        OutlinedButton({ fields["caption"]=t }) {Text(t)}
    } }
    val name=fields["Store"].orEmpty()
    val codes=runCatching{
        buildList {
            add(fields["caption"].orEmpty().ifBlank{"Scan to pay"} to payload("UPI",fields["UPI ID"].orEmpty(),name))
            for(key in listOf("Menu URL","Review URL","WhatsApp")){
                val v=fields[key].orEmpty()
                if(v.isNotBlank()) add(key.removeSuffix(" URL") to payload(if(key=="WhatsApp") key else "Website",v))
            }
        }
    }
    if(codes.isFailure){ Text(codes.exceptionOrNull()?.message.orEmpty()); return }
    val values=codes.getOrThrow()
    val details=fields.toMap()
    fun draw(c:Canvas){
        val ink=Color.parseColor(when(theme){"Diwali"->"#923400";"Holi"->"#811361";else->"#005154"})
        val p=Paint(Paint.ANTI_ALIAS_FLAG).apply {color=ink;textAlign=Paint.Align.CENTER;isFakeBoldText=true}
        fun label(text:String,x:Float,y:Float,width:Int,pt:Float){
            p.textSize=pt
            if(p.measureText(text)>width) p.textSize*=width/p.measureText(text)
            c.drawText(text,x,y,p)
        }
        c.drawColor(Color.WHITE)
        c.drawRect(0f,0f,595f,16f,p)
        logo?.let{c.drawBitmap(it,null,Rect(257,26,337,106),null)}
        label(name,297f,145f,530,36f)
        label(details["Phone"].orEmpty(),297f,176f,480,18f)
        values.forEachIndexed { i,pair ->
            val big=values.size==1
            val x=if(big)297 else 155+i%2*284
            val y=if(big)205 else 205+i/2*270
            val r=if(big)204 else 107
            c.drawBitmap(render(pair.second,ink,false,pixels=720),null,Rect(x-r,y,x+r,y+r*2),null)
            label(pair.first,x.toFloat(),y+2*r+20f,250,19f)
        }
        label(details["UPI ID"].orEmpty(),297f,759f,530,19f)
        label(details["Thank you message"].orEmpty(),297f,807f,530,24f)
    }
    val preview by produceState<Bitmap?>(null,details,logo,theme){
        delay(280)
        value=withContext(Dispatchers.Default){runCatching{Bitmap.createBitmap(595,842,Bitmap.Config.ARGB_8888).also{draw(Canvas(it))}}.getOrNull()}
    }
    preview?.let { Image(it.asImageBitmap(),"Poster preview",Modifier.fillMaxWidth().height(380.dp)) }
    Text("Verify the UPI ID and scan each printed code before display.")
    Output("poster.pdf","application/pdf","Print $size PDF"){ out ->
        val w=when(size){"A5"->420;"Counter"->298;else->595}
        pdf(out,w,(842*w/595f).toInt(),1){canvas,_ -> canvas.scale(w/595f,w/595f);draw(canvas)}
    }
}

@Composable fun Batch(){
    var input by remember { mutableStateOf("") }
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    val picker=rememberLauncherForActivityResult(GetContent()){uri ->
        if(uri!=null) scope.launch {
            runCatching{withContext(Dispatchers.IO){
                ctx.contentResolver.openInputStream(uri)!!.bufferedReader().use { reader ->
                    val buf=CharArray(65537)
                    var n=0
                    while(n<buf.size){
                        val read=reader.read(buf,n,buf.size-n)
                        if(read<=0)break
                        n+=read
                    }
                    require(n in 1..65536)
                    String(buf,0,n).removePrefix("\uFEFF")
                }
            }}.onSuccess{input=it}.onFailure{Toast.makeText(ctx,"Choose a small CSV",Toast.LENGTH_SHORT).show()}
        }
    }
    Text("CSV without a header · one value per row, optional label in column two. Up to 60 rows.")
    Button({picker.launch("*/*")}){Text("Load CSV")}
    Field("Value,label",input){input=it.take(65536)}
    val rows=remember(input){runCatching{CSVFormat.DEFAULT.parse(input.reader()).use{it.records}.also{ list ->
        require(list.size in 1..60 && list.all{it.size() in 1..2 && it[0].isNotBlank() && it[0].toByteArray().size<=1000})
    }}.getOrNull()}
    if(rows!=null) Output("labels.pdf","application/pdf","Export ${rows.size} stickers"){ out ->
        pdf(out,595,842,(rows.size+11)/12){canvas,page ->
            rows.drop(page*12).take(12).forEachIndexed{ i,row ->
                val x=27+i%3*185
                val y=25+i/3*200
                canvas.drawBitmap(render(row[0],Color.BLACK,false,pixels=540),null,Rect(x,y,x+165,y+165),null)
                canvas.drawText((if(row.size()>1) row[1] else "#${page*12+i+1}").take(23),x+82f,y+178f,Paint().apply{textAlign=Paint.Align.CENTER;textSize=11f})
            }
        }
    } else if(input.isNotBlank()) Text("Check row length and column count.")
}
