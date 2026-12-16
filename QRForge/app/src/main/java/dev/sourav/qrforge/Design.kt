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

import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage

data class Design(val gradient:Boolean=false,val eyes:Boolean=false,val dots:Boolean=false,
    val frame:String="",val logo:Bitmap?=null)

fun Context.loadPhoto(uri:Uri):Bitmap {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    fun read() = contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it,null,options) }
    read()
    while (maxOf(options.outWidth,options.outHeight)/options.inSampleSize > 2048) options.inSampleSize *= 2
    options.inJustDecodeBounds = false
    return requireNotNull(read())
}

@Composable fun Field(title:String,value:String,change:(String)->Unit) {
    OutlinedTextField(value,change,Modifier.fillMaxWidth(),label={ Text(title) })
}

@Composable fun Strip(content:@Composable RowScope.()->Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp),content=content)
}

@Composable fun Output(name:String,mime:String,caption:String,write:(OutputStream)->Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val save = rememberLauncherForActivityResult(CreateDocument(mime)) { uri ->
        if(uri!=null) scope.launch {
            busy=true
            val ok=runCatching { withContext(Dispatchers.IO) {
                ctx.contentResolver.openOutputStream(uri,"wt")!!.use(write)
            } }.isSuccess
            busy=false
            Toast.makeText(ctx,if(ok) "Saved" else "Export failed. Check the inputs and available space.",Toast.LENGTH_LONG).show()
        }
    }
    OutlinedButton({save.launch(name)},enabled=!busy){ Text(if(busy) "Saving…" else caption) }
}

@Composable fun Logo(onLogo:(Bitmap)->Unit) {
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    val pick=rememberLauncherForActivityResult(GetContent()){ uri ->
        if(uri!=null) scope.launch {
            runCatching { withContext(Dispatchers.IO) {
                Bitmap.createScaledBitmap(ctx.loadPhoto(uri),256,256,true)
            } }.onSuccess(onLogo).onFailure { Toast.makeText(ctx,"Unreadable image",Toast.LENGTH_SHORT).show() }
        }
    }
    OutlinedButton({pick.launch("image/*")}) { Text("Add logo") }
}

@Composable fun Designer(value:String,ink:Int,round:Boolean,busy:Boolean,export:(Bitmap,Boolean)->Unit) {
    var past by remember(value){ mutableStateOf(listOf(Design())) }
    var future by remember(value){ mutableStateOf(emptyList<Design>()) }
    val d=past.last()
    fun applyStyle(next:Design){ past=(past+next).takeLast(30); future=emptyList() }
    Text("Design studio",style=MaterialTheme.typography.titleLarge)
    Strip {
        listOf("Gradient" to d.gradient,"Soft eyes" to d.eyes,"Dots" to d.dots).forEachIndexed { i,pair ->
            FilterChip(pair.second,{applyStyle(when(i){
                0 -> d.copy(gradient=!d.gradient)
                1 -> d.copy(eyes=!d.eyes)
                else -> d.copy(dots=!d.dots)
            })},{Text(pair.first)})
        }
        Logo { applyStyle(d.copy(logo=it)) }
        if(d.logo!=null) TextButton({applyStyle(d.copy(logo=null))}){ Text("Remove logo") }
    }
    Field("Frame caption",d.frame){ applyStyle(d.copy(frame=it.take(24))) }
    Strip {
        TextButton({ future=future+d; past=past.dropLast(1) },enabled=past.size>1){ Text("Undo") }
        TextButton({ past=past+future.last(); future=future.dropLast(1) },enabled=future.isNotEmpty()){ Text("Redo") }
        TextButton({ applyStyle(Design(true,true,false,"SCAN ME")) }){Text("Orchid")}
        TextButton({ applyStyle(Design(false,false,true,"PAY HERE")) }){Text("Counter")}
    }
    val content=value
    var failure by remember(value,d,ink,round){mutableStateOf(false)}
    val image by key(value,d,ink,round){produceState<Bitmap?>(null) {
        this.value=null
        this.value=withContext(Dispatchers.Default){ runCatching { render(content,ink,round,d,1440) }.getOrNull() }
        failure=this.value==null
    }}
    if(failure)Text("Unable to generate. Try shorter content.")
    else if(image==null)LinearProgressIndicator(Modifier.fillMaxWidth())
    image?.let { pic ->
        Image(pic.asImageBitmap(),"Styled preview",Modifier.fillMaxWidth().height(268.dp))
        Text("Check the styled code on another phone before printing.")
        Strip {
            Button({export(pic,false)},enabled=!busy){Text("Save PNG")}
            OutlinedButton({export(pic,true)},enabled=!busy){Text("Share")}
            if(LocalStore.current.pro){
            Output("studio.png","image/png","4K PNG"){ out ->
                val source=render(value,ink,round,d,2048)
                check(Bitmap.createScaledBitmap(source,4096,4096,false).compress(Bitmap.CompressFormat.PNG,100,out))
            }
            Output("studio.pdf","application/pdf","PDF"){out -> pdf(out,595,842,1){ canvas,_ ->
                canvas.drawBitmap(pic,null,Rect(48,170,547,669),null)
            }}
            Output("plain.svg","image/svg+xml","Plain SVG"){out -> svg(value,ink,out)}
            }
        }
        Doctor(pic,value)
    }
}

@Composable fun Doctor(source:Bitmap,expected:String) {
    val scope=rememberCoroutineScope()
    var report by remember(source,expected){mutableStateOf("")}
    var fixed by remember(source,expected){mutableStateOf<Bitmap?>(null)}
    Text("QR Health Doctor",style=MaterialTheme.typography.titleMedium)
    Button({
        report="Testing…"
        scope.launch {
            report=runCatching { withContext(Dispatchers.Default){
                val w=source.width
                val h=source.height
                val scanner=BarcodeScanning.getClient()
                try {
                    val results=listOf("Original","Dim","Blur","Damage","Tilt","Small").mapIndexed { i,label ->
                        val sample=when(i){
                            0 -> source
                            2 -> Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(source,96,96,true),w,h,true)
                            5 -> Bitmap.createScaledBitmap(source,128,128,true)
                            else -> Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).also {
                                val c=Canvas(it)
                                c.drawColor(Color.WHITE)
                                if(i==4){ c.scale(.68f,.85f); c.skew(.32f,0f) }
                                c.drawBitmap(source,0f,0f,null)
                                if(i==1) c.drawColor(0xb0000000.toInt())
                                if(i==3) c.drawRect(w*.42f,h*.42f,w*.58f,h*.58f,Paint().apply{color=Color.WHITE})
                            }
                        }
                        label to scanner.process(InputImage.fromBitmap(sample,0)).await().any{it.rawValue==expected}
                    }
                    val light=(0..49).flatMap { x -> (0..49).map { y -> Color.luminance(source.getPixel(x*w/50,y*h/50)) } }
                    val contrast=(light.max()+.05f)/(light.min()+.05f)
                    "Decoded ${results.count{it.second}}/6 simulations · sampled contrast %.1f:1\n".format(contrast)+
                        results.joinToString("\n"){it.first+if(it.second) " ✓" else " — failed"}
                } finally { scanner.close() }
            } }.getOrDefault("Unable to test image")
        }
    },enabled=report!="Testing…"){ Text("Run scan tests") }
    if(report.isNotEmpty()){
        Text(report)
        Text("Simulations only. Print a sample at your intended size and test it.")
        TextButton({fixed=runCatching{render(expected,Color.BLACK,false)}.getOrNull()}){Text("Auto fix · rebuild in black and white")}
        fixed?.let {pic -> Output("fixed.png","image/png","Save clean code"){pic.compress(Bitmap.CompressFormat.PNG,100,it)}}
    }
}

@Composable fun CompareCode(scan:String,saved:List<String>){
    var baseline by remember {mutableStateOf("")}
    Field("Original content to compare",baseline){baseline=it}
    Strip { saved.forEach { item -> OutlinedButton({baseline=item}){Text(item.take(28))} } }
    if(baseline.isNotBlank()){
        Text(if(scan==baseline)"Exact match" else "Content changed",style=MaterialTheme.typography.titleMedium)
        if(baseline.startsWith("upi:",true)){
            for(key in listOf("pa","pn","am")){
                fun field(s:String)=runCatching{Uri.parse(s).getQueryParameters(key).joinToString().ifBlank{"—"}}.getOrDefault("—")
                Text("$key   ${field(baseline)} → ${field(scan)}")
            }
            Text("Comparison only. Verify the recipient independently.")
        }
    }
}
